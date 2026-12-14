package com.visagtrm.mensajeria;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.visagtrm.alerta.RepositorioAvisos;
import com.visagtrm.telegram.ClienteTelegram;

@Component
public class ConsumidorMensajes {

    private final ClienteTelegram telegram;
    private final RepositorioAvisos avisos;

    public ConsumidorMensajes(ClienteTelegram telegram, RepositorioAvisos avisos) {
        this.telegram = telegram;
        this.avisos = avisos;
    }

    @RabbitListener(queues = ConfiguracionColas.MENSAJES)
    public void enviar(MensajeSaliente mensaje) {
        if (mensaje.avisoId() != null && avisos.yaEnviado(mensaje.avisoId())) {
            return;
        }
        telegram.enviar(mensaje.chatId(), mensaje.texto());
        if (mensaje.avisoId() != null) {
            avisos.marcarEnviado(mensaje.avisoId());
        }
    }
}
