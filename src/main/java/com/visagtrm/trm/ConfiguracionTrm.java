package com.visagtrm.trm;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class ConfiguracionTrm {

    @Bean
    ClienteTrm clienteTrm(
            @Value("${trm.url}") String url,
            @Value("${trm.tiempo-conexion}") Duration tiempoConexion,
            @Value("${trm.tiempo-respuesta}") Duration tiempoRespuesta,
            @Value("${trm.intentos}") int intentos,
            @Value("${trm.espera-inicial}") Duration esperaInicial) {
        return new ClienteTrm(crearHttp(url, tiempoConexion, tiempoRespuesta), intentos, esperaInicial, Pausa.real());
    }

    public static RestClient crearHttp(String url, Duration tiempoConexion, Duration tiempoRespuesta) {
        HttpClient cliente = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(tiempoConexion)
                .build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(cliente);
        fabrica.setReadTimeout(tiempoRespuesta);
        return RestClient.builder()
                .baseUrl(url)
                .requestFactory(fabrica)
                .defaultHeader("Accept", "application/json")
                .build();
    }
}
