package com.visagtrm.telegram;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.visagtrm.bot.ServicioBot;

@RestController
public class WebhookController {

    public static final String ENCABEZADO_SECRETO = "X-Telegram-Bot-Api-Secret-Token";

    private static final Logger log = LoggerFactory.getLogger(WebhookController.class);

    private final ServicioBot bot;
    private final ClienteTelegram telegram;
    private final byte[] secreto;

    public WebhookController(ServicioBot bot, ClienteTelegram telegram, @Value("${telegram.secreto}") String secreto) {
        this.bot = bot;
        this.telegram = telegram;
        this.secreto = secreto == null ? new byte[0] : secreto.getBytes(StandardCharsets.UTF_8);
    }

    @PostMapping("/telegram/webhook")
    public ResponseEntity<Void> recibir(
            @RequestHeader(name = ENCABEZADO_SECRETO, required = false) String recibido,
            @RequestBody Actualizacion actualizacion) {
        if (!secretoValido(recibido)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        bot.procesar(actualizacion).ifPresent(respuesta -> {
            try {
                telegram.enviar(respuesta.chatId(), respuesta.texto());
            } catch (TelegramException e) {
                log.warn("No se pudo responder: {}", e.getMessage());
            }
        });
        return ResponseEntity.ok().build();
    }

    private boolean secretoValido(String recibido) {
        if (secreto.length == 0 || recibido == null) {
            return false;
        }
        return MessageDigest.isEqual(secreto, recibido.getBytes(StandardCharsets.UTF_8));
    }
}
