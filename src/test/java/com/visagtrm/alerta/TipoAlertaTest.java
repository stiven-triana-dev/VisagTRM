package com.visagtrm.alerta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class TipoAlertaTest {

    @ParameterizedTest
    @CsvSource({"menor, MENOR", "MENOR, MENOR", " baja , MENOR", "<, MENOR", "mayor, MAYOR", "Sube, MAYOR", ">, MAYOR"})
    void entiendeLasFormasDeEscribirlo(String texto, TipoAlerta esperado) {
        assertThat(TipoAlerta.desdeTexto(texto)).isEqualTo(esperado);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"igual", "=", "menorr"})
    void rechazaLoQueNoEntiende(String texto) {
        assertThatThrownBy(() -> TipoAlerta.desdeTexto(texto))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("«menor» o «mayor»");
    }
}
