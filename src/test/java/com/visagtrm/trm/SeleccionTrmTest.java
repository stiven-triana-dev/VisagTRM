package com.visagtrm.trm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

class SeleccionTrmTest {

    private static Trm trm(int desde, int hasta) {
        return new Trm(new BigDecimal("3500"), LocalDate.of(2026, 12, desde), LocalDate.of(2026, 12, hasta));
    }

    @Test
    void quitaLaTrmQueTodaviaNoRige() {
        List<Trm> trms = List.of(trm(15, 15), trm(12, 14), trm(11, 11));
        assertThat(SeleccionTrm.hastaHoy(trms, LocalDate.of(2026, 12, 14)))
                .extracting(Trm::desde)
                .containsExactly(LocalDate.of(2026, 12, 12), LocalDate.of(2026, 12, 11));
    }

    @Test
    void elDiaQueEmpiezaARegirSiCuenta() {
        assertThat(SeleccionTrm.hastaHoy(List.of(trm(15, 15), trm(12, 14)), LocalDate.of(2026, 12, 15)))
                .first().extracting(Trm::desde).isEqualTo(LocalDate.of(2026, 12, 15));
    }

    @Test
    void siTodasSonFuturasNoInventaUna() {
        assertThatThrownBy(() -> SeleccionTrm.hastaHoy(List.of(trm(15, 15)), LocalDate.of(2026, 12, 14)))
                .isInstanceOf(TrmNoDisponibleException.class);
    }
}
