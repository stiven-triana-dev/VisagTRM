package com.visagtrm.alerta;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.visagtrm.trm.Trm;

public record Variacion(BigDecimal diferencia, BigDecimal porcentaje) {

    public static Variacion entre(Trm anterior, Trm actual) {
        BigDecimal diferencia = actual.valor().subtract(anterior.valor());
        BigDecimal porcentaje = diferencia
                .multiply(BigDecimal.valueOf(100))
                .divide(anterior.valor(), 2, RoundingMode.HALF_UP);
        return new Variacion(diferencia, porcentaje);
    }

    public boolean subio() {
        return diferencia.signum() > 0;
    }

    public boolean bajo() {
        return diferencia.signum() < 0;
    }
}
