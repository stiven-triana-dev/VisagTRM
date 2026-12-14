package com.visagtrm.bot;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.regex.Pattern;

public final class Numeros {

    private static final Pattern CON_PUNTOS_DE_MIL = Pattern.compile("\\d{1,3}(\\.\\d{3})+(,\\d{1,2})?");
    private static final Pattern CON_COMA_DECIMAL = Pattern.compile("\\d+(,\\d{1,2})?");
    private static final Pattern CON_PUNTO_DECIMAL = Pattern.compile("\\d+\\.\\d{1,2}");

    private Numeros() {
    }

    public static Optional<BigDecimal> leerPesos(String texto) {
        if (texto == null) {
            return Optional.empty();
        }
        String limpio = texto.trim().replace("$", "").replace(" ", "");
        if (CON_PUNTOS_DE_MIL.matcher(limpio).matches()) {
            return Optional.of(new BigDecimal(limpio.replace(".", "").replace(',', '.')));
        }
        if (CON_COMA_DECIMAL.matcher(limpio).matches()) {
            return Optional.of(new BigDecimal(limpio.replace(',', '.')));
        }
        if (CON_PUNTO_DECIMAL.matcher(limpio).matches()) {
            return Optional.of(new BigDecimal(limpio));
        }
        return Optional.empty();
    }

    public static Optional<Integer> leerEntero(String texto) {
        if (texto == null || !texto.trim().matches("\\d{1,4}")) {
            return Optional.empty();
        }
        return Optional.of(Integer.parseInt(texto.trim()));
    }
}
