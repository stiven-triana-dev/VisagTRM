package com.visagtrm.bot;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class LimiteMensajes {

    public enum Decision {
        PERMITIR,
        AVISAR,
        IGNORAR
    }

    private static final Logger log = LoggerFactory.getLogger(LimiteMensajes.class);

    private final StringRedisTemplate redis;
    private final int porMinuto;

    public LimiteMensajes(StringRedisTemplate redis, @Value("${bot.mensajes-por-minuto}") int porMinuto) {
        this.redis = redis;
        this.porMinuto = porMinuto;
    }

    public Decision revisar(long chatId) {
        try {
            String clave = "limite:" + chatId;
            Long cuenta = redis.opsForValue().increment(clave);
            if (cuenta != null && cuenta == 1) {
                redis.expire(clave, Duration.ofMinutes(1));
            }
            if (cuenta == null || cuenta <= porMinuto) {
                return Decision.PERMITIR;
            }
            return cuenta == porMinuto + 1 ? Decision.AVISAR : Decision.IGNORAR;
        } catch (RuntimeException e) {
            log.warn("No se pudo revisar el límite de mensajes: {}", e.getClass().getSimpleName());
            return Decision.PERMITIR;
        }
    }
}
