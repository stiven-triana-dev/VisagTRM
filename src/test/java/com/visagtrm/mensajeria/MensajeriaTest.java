package com.visagtrm.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import com.visagtrm.telegram.ClienteTelegram;
import com.visagtrm.telegram.TelegramException;

class MensajeriaTest {

    private final RabbitTemplate rabbit = mock(RabbitTemplate.class);
    private final ClienteTelegram telegram = mock(ClienteTelegram.class);
    private final Mensajeria mensajeria = new Mensajeria(rabbit, telegram);
    private final MensajeSaliente mensaje = MensajeSaliente.respuesta(5L, "hola");

    @Test
    void ponLaRespuestaEnLaColaSinTocarTelegram() {
        mensajeria.responder(mensaje);

        verify(rabbit).convertAndSend("", ConfiguracionColas.MENSAJES, mensaje);
        verify(telegram, never()).enviar(anyLong(), anyString());
    }

    @Test
    void siRabbitMqSeCaeRespondeDirecto() {
        doThrow(new AmqpConnectException(new RuntimeException("caído")))
                .when(rabbit).convertAndSend(anyString(), anyString(), any(Object.class));

        mensajeria.responder(mensaje);

        verify(telegram).enviar(5L, "hola");
    }

    @Test
    void siFallanLosDosNoRompeElWebhook() {
        doThrow(new AmqpConnectException(new RuntimeException("caído")))
                .when(rabbit).convertAndSend(anyString(), anyString(), any(Object.class));
        doThrow(new TelegramException("no", null)).when(telegram).enviar(anyLong(), anyString());

        assertThatCode(() -> mensajeria.responder(mensaje)).doesNotThrowAnyException();
    }

    @Test
    void encolarDiceSiPudo() {
        assertThat(mensajeria.encolar(mensaje)).isTrue();
        doThrow(new AmqpConnectException(new RuntimeException("caído")))
                .when(rabbit).convertAndSend(eq(""), anyString(), any(Object.class));
        assertThat(mensajeria.encolar(mensaje)).isFalse();
    }
}
