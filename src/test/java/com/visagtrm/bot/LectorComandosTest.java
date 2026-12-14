package com.visagtrm.bot;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.visagtrm.alerta.TipoAlerta;

class LectorComandosTest {

    @ParameterizedTest
    @ValueSource(strings = {"/start", "/ayuda", "/help", "/AYUDA"})
    void reconoceLaAyuda(String texto) {
        assertThat(LectorComandos.leer(texto)).isEqualTo(new Comando.Ayuda());
    }

    @Test
    void aceptaElNombreDelBotDespuesDelComando() {
        assertThat(LectorComandos.leer("/hoy@VisagTrmBot")).isEqualTo(new Comando.Hoy());
    }

    @Test
    void historialUsaSieteDiasSiNoSeDice() {
        assertThat(LectorComandos.leer("/historial")).isEqualTo(new Comando.Historial(7));
        assertThat(LectorComandos.leer("/historial 30")).isEqualTo(new Comando.Historial(30));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/historial 0", "/historial 31", "/historial siete"})
    void historialFueraDeRango(String texto) {
        assertThat(LectorComandos.leer(texto)).isInstanceOf(Comando.Invalido.class);
    }

    @Test
    void leeUnaAlertaCompleta() {
        assertThat(LectorComandos.leer("/alerta menor 3.500"))
                .isEqualTo(new Comando.NuevaAlerta(TipoAlerta.MENOR, new BigDecimal("3500")));
        assertThat(LectorComandos.leer("  /alerta   MAYOR   3600,50 "))
                .isEqualTo(new Comando.NuevaAlerta(TipoAlerta.MAYOR, new BigDecimal("3600.50")));
    }

    @Test
    void explicaCadaErrorDeUnaAlerta() {
        assertThat(LectorComandos.leer("/alerta menor")).isEqualTo(new Comando.Invalido("Escríbela así: /alerta menor 3500 o /alerta mayor 3600"));
        assertThat(((Comando.Invalido) LectorComandos.leer("/alerta igual 3500")).motivo()).contains("«menor» o «mayor»");
        assertThat(((Comando.Invalido) LectorComandos.leer("/alerta menor tres")).motivo()).contains("No entendí el valor «tres»");
        assertThat(((Comando.Invalido) LectorComandos.leer("/alerta menor 500")).motivo()).contains("entre $1.000 y $20.000");
    }

    @Test
    void leeBorrarYListar() {
        assertThat(LectorComandos.leer("/borrar 2")).isEqualTo(new Comando.Borrar(2));
        assertThat(LectorComandos.leer("/alertas")).isEqualTo(new Comando.ListarAlertas());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/borrar", "/borrar 0", "/borrar dos", "/borrar 1 2"})
    void borrarNecesitaUnNumeroValido(String texto) {
        assertThat(LectorComandos.leer(texto)).isInstanceOf(Comando.Invalido.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"hola", "/comprar", "dólar"})
    void loDemasEsDesconocido(String texto) {
        assertThat(LectorComandos.leer(texto)).isEqualTo(new Comando.Desconocido());
    }
}
