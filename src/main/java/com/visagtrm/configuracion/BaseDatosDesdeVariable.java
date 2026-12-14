package com.visagtrm.configuracion;

import java.util.Map;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

public class BaseDatosDesdeVariable implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment entorno, SpringApplication aplicacion) {
        String direccion = entorno.getProperty("DATABASE_URL");
        if (direccion == null || direccion.isBlank()) {
            return;
        }
        DireccionBaseDatos.Conexion conexion = DireccionBaseDatos.convertir(direccion);
        entorno.getPropertySources().addFirst(new MapPropertySource("baseDatosDesdeVariable", Map.of(
                "spring.datasource.url", conexion.url(),
                "spring.datasource.username", conexion.usuario(),
                "spring.datasource.password", conexion.clave())));
    }
}
