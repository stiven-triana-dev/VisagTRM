package com.visagtrm.mensajeria;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import com.visagtrm.telegram.ClienteTelegram;
import com.visagtrm.telegram.TelegramException;

@Component
public class Mensajeria {

    private static final Logger log = LoggerFactory.getLogger(Mensajeria.class);

    private final RabbitTemplate rabbit;
    private final ClienteTelegram telegram;

    public Mensajeria(RabbitTemplate rabbit, ClienteTelegram telegram) {
        this.rabbit = rabbit;
        this.telegram = telegram;
    }

    public boolean encolar(MensajeSaliente mensaje) {
        try {
            rabbit.convertAndSend("", ConfiguracionColas.MENSAJES, mensaje);
            return true;
        } catch (AmqpException e) {
            log.warn("No se pudo poner el mensaje en la cola: {}", e.getClass().getSimpleName());
            return false;
        }
    }

    public void responder(MensajeSaliente mensaje) {
        if (encolar(mensaje)) {
            return;
        }
        try {
            telegram.enviar(mensaje.chatId(), mensaje.texto());
        } catch (TelegramException e) {
            log.warn("No se pudo responder directamente: {}", e.getMessage());
        }
    }
}
