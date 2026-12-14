package com.visagtrm.mensajeria;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ConfiguracionColas {

    public static final String MENSAJES = "visagtrm.mensajes";
    public static final String FALLIDOS = "visagtrm.mensajes.fallidos";

    @Bean
    Queue colaMensajes() {
        return QueueBuilder.durable(MENSAJES)
                .deadLetterExchange("")
                .deadLetterRoutingKey(FALLIDOS)
                .build();
    }

    @Bean
    Queue colaFallidos() {
        return QueueBuilder.durable(FALLIDOS).build();
    }

    @Bean
    MessageConverter convertidorJson() {
        return new JacksonJsonMessageConverter("com.visagtrm.mensajeria");
    }
}
