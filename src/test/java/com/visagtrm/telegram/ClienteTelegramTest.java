package com.visagtrm.telegram;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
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
        return cliente(token, Duration.ofSeconds(5));
    }

    private ClienteTelegram cliente(String token, Duration respuesta) {
        return new ClienteTelegram(
                ConfiguracionTrm.crearHttp(telegram.baseUrl(), Duration.ofSeconds(5), respuesta), token);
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

        assertThatThrownBy(() -> cliente("TOKEN-DE-PRUEBA", Duration.ofMillis(500)).enviar(1L, "hola")).isInstanceOf(TelegramException.class);
    }

    @Test
    void sinTokenNoIntentaEnviar() {
        assertThatThrownBy(() -> cliente(" ").enviar(1L, "hola"))
                .isInstanceOf(TelegramException.class)
                .hasMessageContaining("TELEGRAM_TOKEN");
        telegram.verify(0, postRequestedFor(urlEqualTo(RUTA)));
    }

    @Test
    void registraElWebhookConElSecretoYSoloMensajes() {
        telegram.stubFor(post(urlEqualTo("/botTOKEN-DE-PRUEBA/setWebhook")).willReturn(okJson("{\"ok\":true,\"result\":true}")));

        cliente("TOKEN-DE-PRUEBA").registrarWebhook("https://visagtrm.onrender.com/telegram/webhook", "secreto");

        telegram.verify(postRequestedFor(urlEqualTo("/botTOKEN-DE-PRUEBA/setWebhook")).withRequestBody(equalToJson("""
                {"url":"https://visagtrm.onrender.com/telegram/webhook","secret_token":"secreto",
                 "allowed_updates":["message"],"max_connections":5}""")));
    }

    @Test
    void registraElMenuDeComandos() {
        telegram.stubFor(post(urlEqualTo("/botTOKEN-DE-PRUEBA/setMyCommands")).willReturn(okJson("{\"ok\":true}")));

        cliente("TOKEN-DE-PRUEBA").registrarComandos(RegistroWebhook.COMANDOS);

        telegram.verify(postRequestedFor(urlEqualTo("/botTOKEN-DE-PRUEBA/setMyCommands"))
                .withRequestBody(matchingJsonPath("$.commands[0].command", com.github.tomakehurst.wiremock.client.WireMock.equalTo("hoy")))
                .withRequestBody(matchingJsonPath("$.commands.length()", com.github.tomakehurst.wiremock.client.WireMock.equalTo("6"))));
    }

    @Test
    void siTelegramNoConfirmaEsUnError() {
        telegram.stubFor(post(urlEqualTo("/botTOKEN-DE-PRUEBA/setWebhook")).willReturn(okJson("{\"ok\":false}")));

        assertThatThrownBy(() -> cliente("TOKEN-DE-PRUEBA").registrarWebhook("https://x/telegram/webhook", "s"))
                .isInstanceOf(TelegramException.class)
                .hasMessageContaining("no confirmó setWebhook");
    }

    @Test
    void elRegistroAlArrancarUsaLaDireccionPublicaYNoRompeSiFalla() {
        telegram.stubFor(post(urlEqualTo("/botTOKEN-DE-PRUEBA/setWebhook")).willReturn(okJson("{\"ok\":true}")));
        telegram.stubFor(post(urlEqualTo("/botTOKEN-DE-PRUEBA/setMyCommands")).willReturn(aResponse().withStatus(500)));

        new RegistroWebhook(cliente("TOKEN-DE-PRUEBA"), "https://visagtrm.onrender.com/", "s", "TOKEN-DE-PRUEBA").run(null);

        telegram.verify(postRequestedFor(urlEqualTo("/botTOKEN-DE-PRUEBA/setWebhook"))
                .withRequestBody(matchingJsonPath("$.url", com.github.tomakehurst.wiremock.client.WireMock.equalTo("https://visagtrm.onrender.com/telegram/webhook"))));
    }

    @Test
    void sinDireccionPublicaNoRegistraNada() {
        new RegistroWebhook(cliente("TOKEN-DE-PRUEBA"), "", "s", "TOKEN-DE-PRUEBA").run(null);
        new RegistroWebhook(cliente(""), "https://x", "s", "").run(null);

        telegram.verify(0, postRequestedFor(com.github.tomakehurst.wiremock.client.WireMock.anyUrl()));
    }

    @Test
    void elSecretoQueVeTelegramSoloTieneCaracteresPermitidos() {
        String secreto = SecretoWebhook.paraTelegram("dGhpcyBpcyBiYXNlNjQ+/==");

        org.assertj.core.api.Assertions.assertThat(secreto).matches("[0-9a-f]{64}");
        org.assertj.core.api.Assertions.assertThat(SecretoWebhook.paraTelegram("dGhpcyBpcyBiYXNlNjQ+/==")).isEqualTo(secreto);
        org.assertj.core.api.Assertions.assertThat(SecretoWebhook.paraTelegram(" ")).isEmpty();
    }

    @Test
    void registrarSinTokenNoLlamaATelegram() {
        assertThatThrownBy(() -> cliente(" ").registrarWebhook("https://x/telegram/webhook", "s"))
                .isInstanceOf(TelegramException.class)
                .hasMessageContaining("TELEGRAM_TOKEN");
        telegram.verify(0, postRequestedFor(com.github.tomakehurst.wiremock.client.WireMock.anyUrl()));
    }

    @Test
    void unaRespuestaVaciaDeTelegramEsUnError() {
        telegram.stubFor(post(urlEqualTo("/botTOKEN-DE-PRUEBA/setMyCommands")).willReturn(aResponse().withStatus(200)));

        assertThatThrownBy(() -> cliente("TOKEN-DE-PRUEBA").registrarComandos(RegistroWebhook.COMANDOS))
                .isInstanceOf(TelegramException.class)
                .hasMessageContaining("no confirmó setMyCommands");
    }

    @Test
    void siTelegramRechazaElRegistroNoRompeElArranque() {
        telegram.stubFor(post(urlEqualTo("/botTOKEN-DE-PRUEBA/setWebhook")).willReturn(aResponse().withStatus(401)));

        new RegistroWebhook(cliente("TOKEN-DE-PRUEBA"), "https://x", "s", "TOKEN-DE-PRUEBA").run(null);

        telegram.verify(0, postRequestedFor(urlEqualTo("/botTOKEN-DE-PRUEBA/setMyCommands")));
    }

    @Test
    void sinSecretoNoRegistraNada() {
        new RegistroWebhook(cliente("TOKEN-DE-PRUEBA"), "https://x", null, "TOKEN-DE-PRUEBA").run(null);
        new RegistroWebhook(cliente("TOKEN-DE-PRUEBA"), null, "s", "TOKEN-DE-PRUEBA").run(null);

        telegram.verify(0, postRequestedFor(com.github.tomakehurst.wiremock.client.WireMock.anyUrl()));
        org.assertj.core.api.Assertions.assertThat(SecretoWebhook.paraTelegram(null)).isEmpty();
    }
}
