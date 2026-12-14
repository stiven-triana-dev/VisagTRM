package com.visagtrm.telegram;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.visagtrm.trm.ConfiguracionTrm;

@Configuration
public class ConfiguracionTelegram {

    @Bean
    ClienteTelegram clienteTelegram(
            @Value("${telegram.url}") String url,
            @Value("${telegram.token}") String token,
            @Value("${telegram.tiempo-conexion}") Duration tiempoConexion,
            @Value("${telegram.tiempo-respuesta}") Duration tiempoRespuesta) {
        return new ClienteTelegram(ConfiguracionTrm.crearHttp(url, tiempoConexion, tiempoRespuesta), token);
    }
}
