package com.visagtrm.bot;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class Formato {

    private static final Locale ESPANOL = Locale.of("es", "CO");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", ESPANOL);
    private static final DateTimeFormatter FECHA_CORTA = DateTimeFormatter.ofPattern("d MMM", ESPANOL);

    private Formato() {
    }

    public static String pesos(BigDecimal valor) {
        DecimalFormatSymbols simbolos = new DecimalFormatSymbols(ESPANOL);
        simbolos.setGroupingSeparator('.');
        simbolos.setDecimalSeparator(',');
        DecimalFormat formato = new DecimalFormat("#,##0.00", simbolos);
        BigDecimal redondeado = valor.setScale(2, RoundingMode.HALF_UP);
        String texto = formato.format(redondeado.abs());
        return (redondeado.signum() < 0 ? "-$" : "$") + texto;
    }

    public static String porcentaje(BigDecimal valor) {
        DecimalFormatSymbols simbolos = new DecimalFormatSymbols(ESPANOL);
        simbolos.setDecimalSeparator(',');
        return new DecimalFormat("0.00", simbolos).format(valor.setScale(2, RoundingMode.HALF_UP)) + " %";
    }

    public static String fecha(LocalDate fecha) {
        return FECHA.format(fecha);
    }

    public static String fechaCorta(LocalDate fecha) {
        return FECHA_CORTA.format(fecha).replace(".", "");
    }
}
