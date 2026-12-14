package com.visagtrm.bot;

import java.math.BigDecimal;

import com.visagtrm.alerta.TipoAlerta;

public sealed interface Comando {

    record Ayuda() implements Comando {
    }

    record Hoy() implements Comando {
    }

    record Historial(int dias) implements Comando {
    }

    record NuevaAlerta(TipoAlerta tipo, BigDecimal umbral) implements Comando {
    }

    record ListarAlertas() implements Comando {
    }

    record Borrar(int numero) implements Comando {
    }

    record Invalido(String motivo) implements Comando {
    }

    record Desconocido() implements Comando {
    }
}
