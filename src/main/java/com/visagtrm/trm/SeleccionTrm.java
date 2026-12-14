package com.visagtrm.trm;

import java.time.LocalDate;
import java.util.List;

public final class SeleccionTrm {

    private SeleccionTrm() {
    }

    public static List<Trm> hastaHoy(List<Trm> trms, LocalDate hoy) {
        List<Trm> vigentes = trms;
        if (vigentes.isEmpty()) {
            throw new TrmNoDisponibleException("La API solo devolvió TRM que todavía no rigen");
        }
        return vigentes;
    }
}
