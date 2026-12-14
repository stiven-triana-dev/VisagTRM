package com.visagtrm.telegram;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class RegistroWebhook implements ApplicationRunner {

    public static final Map<String, String> COMANDOS = new LinkedHashMap<>();

    static {
        COMANDOS.put("hoy", "La TRM vigente");
        COMANDOS.put("historial", "Las últimas TRM, por ejemplo /historial 7");
        COMANDOS.put("alerta", "Crear una alerta, por ejemplo /alerta menor 3500");
        COMANDOS.put("alertas", "Ver mis alertas");
        COMANDOS.put("borrar", "Borrar una alerta, por ejemplo /borrar 2");
        COMANDOS.put("ayuda", "Cómo usar el bot");
    }

    private static final Logger log = LoggerFactory.getLogger(RegistroWebhook.class);

    private final ClienteTelegram telegram;
    private final String urlPublica;
    private final String secreto;
    private final String token;

    public RegistroWebhook(
            ClienteTelegram telegram,
            @Value("${bot.url-publica}") String urlPublica,
            @Value("${telegram.secreto}") String secreto,
            @Value("${telegram.token}") String token) {
        this.telegram = telegram;
        this.urlPublica = urlPublica;
        this.secreto = secreto;
        this.token = token;
    }

    @Override
    public void run(ApplicationArguments argumentos) {
        if (vacio(urlPublica) || vacio(secreto) || vacio(token)) {
            log.info("Webhook sin registrar: faltan la dirección pública, el secreto o el token");
            return;
        }
        String direccion = urlPublica.replaceAll("/+$", "") + "/telegram/webhook";
        try {
            telegram.registrarWebhook(direccion, SecretoWebhook.paraTelegram(secreto));
            telegram.registrarComandos(COMANDOS);
            log.info("Webhook registrado en {}", direccion);
        } catch (TelegramException e) {
            log.warn("No se pudo registrar el webhook: {}", e.getMessage());
        }
    }

    private static boolean vacio(String texto) {
        return texto == null || texto.isBlank();
    }
}
