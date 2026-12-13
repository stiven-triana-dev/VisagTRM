package com.visagtrm.alerta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class AlertaTest {

    private static BigDecimal pesos(String valor) {
        return new BigDecimal(valor);
    }

    @ParameterizedTest
    @CsvSource({
            "MENOR, 3500, 3499.99, true",
            "MENOR, 3500, 3500.00, false",
            "MENOR, 3500, 3500.01, false",
            "MAYOR, 3600, 3600.01, true",
            "MAYOR, 3600, 3600, false",
            "MAYOR, 3600, 3599.99, false"
    })
    void secumpleSoloAlCruzarElValorNoAlIgualarlo(TipoAlerta tipo, String umbral, String valor, boolean esperado) {
        assertThat(new Alerta(tipo, pesos(umbral)).seCumple(pesos(valor))).isEqualTo(esperado);
    }

    @Test
    void avisaCuandoElDolarCruzaElValor() {
        Alerta alerta = new Alerta(TipoAlerta.MENOR, pesos("3500"));
        assertThat(alerta.debeAvisar(pesos("3520.10"), pesos("3498.75"))).isTrue();
    }

    @Test
    void noRepiteElAvisoSiElDolarSigueDelMismoLado() {
        Alerta alerta = new Alerta(TipoAlerta.MENOR, pesos("3500"));
        assertThat(alerta.debeAvisar(pesos("3490"), pesos("3480"))).isFalse();
    }

    @Test
    void avisaDeNuevoSiElDolarVolvioACruzar() {
        Alerta alerta = new Alerta(TipoAlerta.MAYOR, pesos("3600"));
        assertThat(alerta.debeAvisar(pesos("3610"), pesos("3590"))).isFalse();
        assertThat(alerta.debeAvisar(pesos("3590"), pesos("3605"))).isTrue();
    }

    @Test
    void sinValorAnteriorAvisaSiYaSeCumple() {
        Alerta alerta = new Alerta(TipoAlerta.MAYOR, pesos("3600"));
        assertThat(alerta.debeAvisar(null, pesos("3650"))).isTrue();
        assertThat(alerta.debeAvisar(null, pesos("3550"))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"999.99", "20000.01", "0", "-3500"})
    void rechazaValoresSinSentido(String umbral) {
        assertThatThrownBy(() -> new Alerta(TipoAlerta.MENOR, pesos(umbral)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("entre $1.000 y $20.000");
    }

    @Test
    void rechazaMasDeDosDecimales() {
        assertThatThrownBy(() -> new Alerta(TipoAlerta.MENOR, pesos("3500.123")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("dos decimales");
    }

    @Test
    void aceptaLosLimitesExactos() {
        assertThat(new Alerta(TipoAlerta.MENOR, pesos("1000")).umbral()).isEqualByComparingTo("1000");
        assertThat(new Alerta(TipoAlerta.MAYOR, pesos("20000.00")).umbral()).isEqualByComparingTo("20000");
    }

    @Test
    void exigeTipoYValor() {
        assertThatThrownBy(() -> new Alerta(null, pesos("3500"))).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Alerta(TipoAlerta.MAYOR, null)).isInstanceOf(NullPointerException.class);
    }
}
