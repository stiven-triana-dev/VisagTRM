package com.visagtrm.trm;

public class TrmNoDisponibleException extends RuntimeException {

    public TrmNoDisponibleException(String mensaje) {
        super(mensaje);
    }

    public TrmNoDisponibleException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
