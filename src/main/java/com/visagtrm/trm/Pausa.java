package com.visagtrm.trm;

import java.time.Duration;

@FunctionalInterface
public interface Pausa {

    void esperar(Duration tiempo) throws InterruptedException;

    static Pausa real() {
        return tiempo -> Thread.sleep(tiempo);
    }
}
