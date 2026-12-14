package com.visagtrm.telegram;

public class TelegramException extends RuntimeException {

    public TelegramException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
