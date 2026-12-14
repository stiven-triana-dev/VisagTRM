package com.visagtrm.configuracion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

class DireccionBaseDatosTest {

    @Test
    void convierteLaDireccionDeNeonConConexionSeguraVerificada() {
        DireccionBaseDatos.Conexion conexion = DireccionBaseDatos.convertir(
                "postgresql://visag_owner:Cl%40ve-123@ep-falso-1.us-east-2.aws.neon.tech/visagtrm?sslmode=require&channel_binding=require");

        assertThat(conexion.url()).isEqualTo("jdbc:postgresql://ep-falso-1.us-east-2.aws.neon.tech/visagtrm"
                + "?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory");
        assertThat(conexion.usuario()).isEqualTo("visag_owner");
        assertThat(conexion.clave()).isEqualTo("Cl@ve-123");
    }

    @Test
    void conservaElPuertoYLasOpciones() {
        DireccionBaseDatos.Conexion conexion = DireccionBaseDatos.convertir(
                "postgres://u:p@servidor:6543/base?options=endpoint%3Dep-x&sslmode=disable");

        assertThat(conexion.url()).isEqualTo("jdbc:postgresql://servidor:6543/base"
                + "?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory&options=endpoint%3Dep-x");
    }

    @Test
    void sinBaseUsaPostgres() {
        assertThat(DireccionBaseDatos.convertir("postgresql://u:p@servidor").url()).startsWith("jdbc:postgresql://servidor/postgres?");
    }

    @ParameterizedTest
    @ValueSource(strings = {"mysql://u:p@servidor/base", "postgresql://servidor/base", "postgresql://u@servidor/base", "no es una dirección"})
    void rechazaDireccionesQueNoSirven(String direccion) {
        assertThatThrownBy(() -> DireccionBaseDatos.convertir(direccion)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void elEntornoUsaLaVariableSiExiste() {
        MockEnvironment entorno = new MockEnvironment().withProperty("DATABASE_URL", "postgresql://u:p@servidor/base");

        new BaseDatosDesdeVariable().postProcessEnvironment(entorno, new SpringApplication());

        assertThat(entorno.getProperty("spring.datasource.url")).startsWith("jdbc:postgresql://servidor/base?sslmode=verify-full");
        assertThat(entorno.getProperty("spring.datasource.username")).isEqualTo("u");
        assertThat(entorno.getProperty("spring.datasource.password")).isEqualTo("p");
    }

    @Test
    void sinLaVariableNoCambiaNada() {
        MockEnvironment entorno = new MockEnvironment();

        new BaseDatosDesdeVariable().postProcessEnvironment(entorno, new SpringApplication());

        assertThat(entorno.getProperty("spring.datasource.url")).isNull();
    }

    @Test
    void sinParametrosNiBarraFinalTambienFunciona() {
        assertThat(DireccionBaseDatos.convertir("postgresql://u:p@servidor/").url()).startsWith("jdbc:postgresql://servidor/?");
        assertThat(DireccionBaseDatos.convertir("postgresql://u:p@servidor/base").url())
                .isEqualTo("jdbc:postgresql://servidor/base?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory");
    }

    @Test
    void unaVariableEnBlancoSeIgnora() {
        MockEnvironment entorno = new MockEnvironment().withProperty("DATABASE_URL", "  ");

        new BaseDatosDesdeVariable().postProcessEnvironment(entorno, new SpringApplication());

        assertThat(entorno.getProperty("spring.datasource.url")).isNull();
    }
}
