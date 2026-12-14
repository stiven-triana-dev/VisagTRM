package com.visagtrm.bot;

import java.math.BigDecimal;
import java.util.Locale;

import com.visagtrm.alerta.Alerta;
import com.visagtrm.alerta.TipoAlerta;

public final class LectorComandos {

    public static final int DIAS_POR_DEFECTO = 7;
    public static final int MAXIMO_DIAS = 30;

    private LectorComandos() {
    }

    public static Comando leer(String texto) {
        if (texto == null || texto.isBlank()) {
            return new Comando.Desconocido();
        }
        String[] partes = texto.trim().split("\\s+");
        String nombre = partes[0].toLowerCase(Locale.ROOT);
        int arroba = nombre.indexOf('@');
        if (arroba > 0) {
            nombre = nombre.substring(0, arroba);
        }
        return switch (nombre) {
            case "/start", "/ayuda", "/help" -> new Comando.Ayuda();
            case "/hoy" -> new Comando.Hoy();
            case "/historial" -> historial(partes);
            case "/alerta" -> alerta(partes);
            case "/alertas" -> new Comando.ListarAlertas();
            case "/borrar" -> borrar(partes);
            default -> new Comando.Desconocido();
        };
    }

    private static Comando historial(String[] partes) {
        if (partes.length == 1) {
            return new Comando.Historial(DIAS_POR_DEFECTO);
        }
        return Numeros.leerEntero(partes[1])
                .filter(dias -> dias >= 1 && dias <= MAXIMO_DIAS)
                .<Comando>map(Comando.Historial::new)
                .orElse(new Comando.Invalido("Escribe cuántos días quieres ver, de 1 a " + MAXIMO_DIAS + ". Ejemplo: /historial 7"));
    }

    private static Comando alerta(String[] partes) {
        if (partes.length != 3) {
            return new Comando.Invalido("Escríbela así: /alerta menor 3500 o /alerta mayor 3600");
        }
        TipoAlerta tipo;
        try {
            tipo = TipoAlerta.desdeTexto(partes[1]);
        } catch (IllegalArgumentException e) {
            return new Comando.Invalido(e.getMessage() + ". Ejemplo: /alerta menor 3500");
        }
        BigDecimal umbral = Numeros.leerPesos(partes[2]).orElse(null);
        if (umbral == null) {
            return new Comando.Invalido("No entendí el valor «" + partes[2] + "». Escríbelo como 3500, 3.500 o 3500,50");
        }
        try {
            new Alerta(tipo, umbral);
        } catch (IllegalArgumentException e) {
            return new Comando.Invalido(e.getMessage());
        }
        return new Comando.NuevaAlerta(tipo, umbral);
    }

    private static Comando borrar(String[] partes) {
        if (partes.length != 2) {
            return new Comando.Invalido("Escribe el número de la alerta. Ejemplo: /borrar 2. Usa /alertas para ver los números.");
        }
        return Numeros.leerEntero(partes[1])
                .filter(numero -> numero >= 1)
                .<Comando>map(Comando.Borrar::new)
                .orElse(new Comando.Invalido("El número de la alerta debe ser un entero, como /borrar 2"));
    }
}
