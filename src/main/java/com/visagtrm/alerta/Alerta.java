package com.visagtrm.alerta;

import java.math.BigDecimal;
import java.util.Objects;

public record Alerta(TipoAlerta tipo, BigDecimal umbral) {

    public static final BigDecimal UMBRAL_MINIMO = new BigDecimal("1000");
    public static final BigDecimal UMBRAL_MAXIMO = new BigDecimal("20000");

    public Alerta {
        Objects.requireNonNull(tipo, "Falta el tipo de alerta");
        Objects.requireNonNull(umbral, "Falta el valor de la alerta");
        if (umbral.compareTo(UMBRAL_MINIMO) < 0 || umbral.compareTo(UMBRAL_MAXIMO) > 0) {
            throw new IllegalArgumentException("El valor debe estar entre $1.000 y $20.000");
        }
        if (umbral.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("El valor puede tener máximo dos decimales");
        }
    }

    public boolean seCumple(BigDecimal valor) {
        int comparacion = valor.compareTo(umbral);
        return tipo == TipoAlerta.MENOR ? comparacion < 0 : comparacion > 0;
    }

    public boolean debeAvisar(BigDecimal valorAnterior, BigDecimal valorNuevo) {
        return seCumple(valorNuevo) && (valorAnterior == null || !seCumple(valorAnterior));
    }
}
