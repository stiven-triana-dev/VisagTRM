package com.visagtrm.telegram;

import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

public class ClienteTelegram {

    public static final int MAXIMO_CARACTERES = 4096;

    private final RestClient http;
    private final String token;

    public ClienteTelegram(RestClient http, String token) {
        this.http = http;
        this.token = token;
    }

    public void enviar(long chatId, String texto) {
        if (token == null || token.isBlank()) {
            throw new TelegramException("Falta el token del bot (TELEGRAM_TOKEN)", null);
        }
        String recortado = texto.length() > MAXIMO_CARACTERES ? texto.substring(0, MAXIMO_CARACTERES) : texto;
        try {
            http.post()
                    .uri("/bot{token}/sendMessage", token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("chat_id", chatId, "text", recortado))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            throw new TelegramException("Telegram no aceptó el mensaje para el chat " + chatId, e);
        }
    }
}
