package com.visagtrm.bot;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.visagtrm.alerta.TipoAlerta;
import com.visagtrm.trm.Trm;

class TextosTest {

    private static Trm trm(String valor, int desde, int hasta) {
        return new Trm(new BigDecimal(valor), LocalDate.of(2026, 12, desde), LocalDate.of(2026, 12, hasta));
    }

    @Test
    void hoyDiceCuantoBajoYHastaCuandoVale() {
        String texto = Textos.hoy(List.of(trm("3507.07", 12, 14), trm("3530.93", 11, 11)));
        assertThat(texto).isEqualTo("""
                Dólar hoy (TRM): $3.507,07
                Bajó $23,86 (-0,68 %) frente a la anterior.
                Vigente hasta el lunes 14 de diciembre.""");
    }

    @Test
    void hoyDiceCuantoSubioYElDiaSiValeUnSoloDia() {
        String texto = Textos.hoy(List.of(trm("3530.93", 11, 11), trm("3486.37", 10, 10)));
        assertThat(texto).contains("Subió $44,56 (+1,28 %)").endsWith("Vigente el viernes 11 de diciembre.");
    }

    @Test
    void hoySinAnteriorNoInventaUnCambio() {
        assertThat(Textos.hoy(List.of(trm("3500", 10, 10)))).doesNotContain("frente a la anterior");
        assertThat(Textos.hoy(List.of(trm("3500", 11, 11), trm("3500.00", 10, 10)))).contains("Sin cambio");
    }

    @Test
    void historialMarcaSiSubioOBajoSinPasarseDeLosDias() {
        String texto = Textos.historial(List.of(trm("3507.07", 12, 14), trm("3530.93", 11, 11), trm("3486.37", 10, 10)), 2);
        assertThat(texto).isEqualTo("""
                Últimas 2 TRM:
                12 dic: $3.507,07 ↓
                11 dic: $3.530,93 ↑""");
    }

    @Test
    void historialConMenosDatosDeLosPedidos() {
        assertThat(Textos.historial(List.of(trm("3500", 10, 10)), 7)).isEqualTo("Últimas 1 TRM:\n10 dic: $3.500,00");
    }

    @Test
    void listaLasAlertasConSuNumeroPropio() {
        String texto = Textos.alertas(List.of(
                new AlertaGuardada(2, TipoAlerta.MENOR, new BigDecimal("3500")),
                new AlertaGuardada(5, TipoAlerta.MAYOR, new BigDecimal("3600.50"))));
        assertThat(texto).isEqualTo("""
                Tus alertas:
                2. Cuando baje de $3.500,00
                5. Cuando suba de $3.600,50

                Para borrar una: /borrar 2""");
        assertThat(Textos.alertas(List.of())).isEqualTo(Textos.SIN_ALERTAS);
    }

    @Test
    void saludaConOSinNombre() {
        assertThat(Textos.ayuda("Ana")).startsWith("Hola, Ana.");
        assertThat(Textos.ayuda(" ")).startsWith("Hola. Soy");
        assertThat(Textos.desconocido(null)).startsWith("No entendí ese mensaje.");
    }
}
