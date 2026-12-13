package com.visagtrm.alerta;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.visagtrm.trm.Trm;

class VariacionTest {

    private static Trm trm(String valor) {
        LocalDate hoy = LocalDate.of(2026, 12, 12);
        return new Trm(new BigDecimal(valor), hoy, hoy);
    }

    @Test
    void calculaCuantoBajo() {
        Variacion variacion = Variacion.entre(trm("3530.93"), trm("3507.07"));
        assertThat(variacion.diferencia()).isEqualByComparingTo("-23.86");
        assertThat(variacion.porcentaje()).isEqualByComparingTo("-0.68");
        assertThat(variacion.bajo()).isTrue();
        assertThat(variacion.subio()).isFalse();
    }

    @Test
    void calculaCuantoSubio() {
        Variacion variacion = Variacion.entre(trm("3500"), trm("3535"));
        assertThat(variacion.diferencia()).isEqualByComparingTo("35");
        assertThat(variacion.porcentaje()).isEqualByComparingTo("1.00");
        assertThat(variacion.subio()).isTrue();
    }

    @Test
    void sinCambioNoSubeNiBaja() {
        Variacion variacion = Variacion.entre(trm("3500"), trm("3500.00"));
        assertThat(variacion.subio()).isFalse();
        assertThat(variacion.bajo()).isFalse();
        assertThat(variacion.porcentaje()).isEqualByComparingTo("0");
    }
}
