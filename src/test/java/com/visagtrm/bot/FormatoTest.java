package com.visagtrm.bot;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class FormatoTest {

    @Test
    void escribeLosPesosComoEnColombia() {
        assertThat(Formato.pesos(new BigDecimal("3507.07"))).isEqualTo("$3.507,07");
        assertThat(Formato.pesos(new BigDecimal("12000"))).isEqualTo("$12.000,00");
        assertThat(Formato.pesos(new BigDecimal("-23.86"))).isEqualTo("-$23,86");
        assertThat(Formato.pesos(new BigDecimal("0.005"))).isEqualTo("$0,01");
    }

    @Test
    void escribeElPorcentajeConComa() {
        assertThat(Formato.porcentaje(new BigDecimal("-0.68"))).isEqualTo("-0,68 %");
        assertThat(Formato.porcentaje(new BigDecimal("1"))).isEqualTo("1,00 %");
    }

    @Test
    void escribeLasFechasEnEspanol() {
        assertThat(Formato.fecha(LocalDate.of(2026, 12, 14))).isEqualTo("lunes 14 de diciembre");
        assertThat(Formato.fechaCorta(LocalDate.of(2026, 12, 14))).isEqualTo("14 dic");
    }
}
