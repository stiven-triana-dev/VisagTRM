package com.visagtrm.alerta;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.visagtrm.trm.Trm;

class RevisorAlertasTest {

    private static final Trm VIGENTE = new Trm(new BigDecimal("3498.75"), LocalDate.of(2026, 12, 12), LocalDate.of(2026, 12, 14));

    @Test
    void elAvisoDiceQueAlertaSeCumplioYLaTrm() {
        var alerta = new RepositorioAvisos.AlertaActiva(1, 9, 2, TipoAlerta.MENOR, new BigDecimal("3500"), null);
        assertThat(RevisorAlertas.textoAviso(alerta, VIGENTE))
                .isEqualTo("Alerta 2: el dólar bajó de $3.500,00. TRM vigente: $3.498,75, hasta el lunes 14 de diciembre.");
    }

    @Test
    void elAvisoDeSubidaDiceSubio() {
        var alerta = new RepositorioAvisos.AlertaActiva(1, 9, 3, TipoAlerta.MAYOR, new BigDecimal("3400"), null);
        assertThat(RevisorAlertas.textoAviso(alerta, VIGENTE)).startsWith("Alerta 3: el dólar subió de $3.400,00.");
    }
}
