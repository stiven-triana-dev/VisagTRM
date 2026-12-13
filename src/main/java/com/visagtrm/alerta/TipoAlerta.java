package com.visagtrm.alerta;

import java.util.Locale;

public enum TipoAlerta {

    MENOR,
    MAYOR;

    public static TipoAlerta desdeTexto(String texto) {
        if (texto != null) {
            switch (texto.trim().toLowerCase(Locale.ROOT)) {
                case "menor", "baja", "<" -> {
                    return MENOR;
                }
                case "mayor", "sube", ">" -> {
                    return MAYOR;
                }
                default -> {
                }
            }
        }
        throw new IllegalArgumentException("El tipo de alerta debe ser «menor» o «mayor»");
    }
}
