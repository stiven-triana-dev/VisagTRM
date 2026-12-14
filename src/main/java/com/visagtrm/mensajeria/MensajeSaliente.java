package com.visagtrm.mensajeria;

public record MensajeSaliente(long chatId, String texto, Long avisoId) {

    public static MensajeSaliente respuesta(long chatId, String texto) {
        return new MensajeSaliente(chatId, texto, null);
    }
}
