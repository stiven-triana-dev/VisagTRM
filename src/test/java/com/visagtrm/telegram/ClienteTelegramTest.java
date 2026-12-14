package com.visagtrm.telegram;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.visagtrm.trm.ConfiguracionTrm;

class ClienteTelegramTest {

    private static final String RUTA = "/botTOKEN-DE-PRUEBA/sendMessage";

    @RegisterExtension
    static WireMockExtension telegram = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    private ClienteTelegram cliente(String token) {
        return new ClienteTelegram(
                ConfiguracionTrm.crearHttp(telegram.baseUrl(), Duration.ofSeconds(1), Duration.ofMillis(500)), token);
    }

    @Test
    void enviaElMensajeAlChatCorrecto() {
        telegram.stubFor(post(urlEqualTo(RUTA)).willReturn(okJson("{\"ok\":true}")));

        cliente("TOKEN-DE-PRUEBA").enviar(12345L, "Dólar hoy: $3.507,07");

        telegram.verify(1, postRequestedFor(urlEqualTo(RUTA))
                .withRequestBody(equalToJson("{\"chat_id\":12345,\"text\":\"Dólar hoy: $3.507,07\"}")));
    }

    @Test
    void recortaLosMensajesMasLargosQueElLimiteDeTelegram() {
        telegram.stubFor(post(urlEqualTo(RUTA)).willReturn(okJson("{\"ok\":true}")));

        cliente("TOKEN-DE-PRUEBA").enviar(1L, "a".repeat(5000));

        telegram.verify(postRequestedFor(urlEqualTo(RUTA))
                .withRequestBody(equalToJson("{\"chat_id\":1,\"text\":\"" + "a".repeat(4096) + "\"}")));
    }

    @Test
    void avisaSiTelegramRechazaElMensaje() {
        telegram.stubFor(post(urlEqualTo(RUTA)).willReturn(aResponse().withStatus(403)));

        assertThatThrownBy(() -> cliente("TOKEN-DE-PRUEBA").enviar(99L, "hola"))
                .isInstanceOf(TelegramException.class)
                .hasMessageContaining("chat 99")
                .hasMessageNotContaining("TOKEN-DE-PRUEBA");
    }

    @Test
    void noSeQuedaEsperandoSiTelegramTarda() {
        telegram.stubFor(post(urlEqualTo(RUTA)).willReturn(okJson("{\"ok\":true}").withFixedDelay(1500)));

        assertThatThrownBy(() -> cliente("TOKEN-DE-PRUEBA").enviar(1L, "hola")).isInstanceOf(TelegramException.class);
    }

    @Test
    void sinTokenNoIntentaEnviar() {
        assertThatThrownBy(() -> cliente(" ").enviar(1L, "hola"))
                .isInstanceOf(TelegramException.class)
                .hasMessageContaining("TELEGRAM_TOKEN");
        telegram.verify(0, postRequestedFor(urlEqualTo(RUTA)));
    }
}
