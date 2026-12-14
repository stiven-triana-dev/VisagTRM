package com.visagtrm.bot;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.visagtrm.telegram.Actualizacion;
import com.visagtrm.telegram.WebhookController;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class BotIntegracionTest {

    private static final String SECRETO = "secreto-de-prueba";
    private static final String TRM = "/resource/32sa-8pi3.json";
    private static final String ENVIAR = "/botTOKEN-DE-PRUEBA/sendMessage";
    private static final AtomicLong SIGUIENTE_ID = new AtomicLong(1000);

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @RegisterExtension
    static WireMockExtension externo = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    @DynamicPropertySource
    static void configurar(DynamicPropertyRegistry registro) {
        registro.add("trm.url", () -> externo.baseUrl() + TRM);
        registro.add("trm.espera-inicial", () -> "1ms");
        registro.add("telegram.url", externo::baseUrl);
        registro.add("telegram.token", () -> "TOKEN-DE-PRUEBA");
        registro.add("telegram.secreto", () -> SECRETO);
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient db;

    @Autowired
    private ServicioBot bot;

    @BeforeEach
    void limpiar() {
        db.sql("TRUNCATE alertas, usuarios, trm, mensajes_procesados").update();
        externo.stubFor(post(urlEqualTo(ENVIAR)).willReturn(okJson("{\"ok\":true}")));
    }

    private static String mensaje(long updateId, long chatId, String tipo, String texto) {
        return """
                {"update_id": %d, "message": {"message_id": 1, "date": 1781395200,
                 "chat": {"id": %d, "type": "%s"}, "from": {"id": %d, "first_name": "Ana"}, "text": "%s"}}
                """.formatted(updateId, chatId, tipo, chatId, texto);
    }

    private ResultActions escribir(long updateId, long chatId, String texto) throws Exception {
        return enviarWebhook(mensaje(updateId, chatId, "private", texto), SECRETO);
    }

    private ResultActions escribir(long chatId, String texto) throws Exception {
        return escribir(SIGUIENTE_ID.incrementAndGet(), chatId, texto);
    }

    private ResultActions enviarWebhook(String cuerpo, String secreto) throws Exception {
        var peticion = MockMvcRequestBuilders.post("/telegram/webhook").contentType(MediaType.APPLICATION_JSON).content(cuerpo);
        if (secreto != null) {
            peticion.header(WebhookController.ENCABEZADO_SECRETO, secreto);
        }
        return mvc.perform(peticion);
    }

    private int respuestasA(long chatId) {
        return externo.countRequestsMatching(postRequestedFor(urlEqualTo(ENVIAR))
                .withRequestBody(matchingJsonPath("$.chat_id", equalTo(String.valueOf(chatId))))
                .build()).getCount();
    }

    private void respuestaContiene(long chatId, String texto) {
        externo.verify(postRequestedFor(urlEqualTo(ENVIAR))
                .withRequestBody(matchingJsonPath("$.chat_id", equalTo(String.valueOf(chatId))))
                .withRequestBody(matchingJsonPath("$.text", containing(texto))));
    }

    private long contar(String tabla) {
        return db.sql("SELECT count(*) FROM " + tabla).query(Long.class).single();
    }

    @Test
    void sinElSecretoNoHaceNada() throws Exception {
        enviarWebhook(mensaje(1, 10, "private", "/start"), null).andExpect(status().isUnauthorized());
        enviarWebhook(mensaje(2, 10, "private", "/start"), "otro-secreto").andExpect(status().isUnauthorized());

        assertThat(contar("mensajes_procesados")).isZero();
        assertThat(contar("usuarios")).isZero();
        assertThat(respuestasA(10)).isZero();
    }

    @Test
    void saludaConElNombreYGuardaAlUsuario() throws Exception {
        escribir(11, "/start").andExpect(status().isOk());

        respuestaContiene(11, "Hola, Ana.");
        assertThat(db.sql("SELECT nombre FROM usuarios WHERE chat_id = 11").query(String.class).single()).isEqualTo("Ana");
    }

    @Test
    void unMensajeRepetidoRecibeUnaSolaRespuesta() throws Exception {
        escribir(500, 12, "/alerta menor 3500").andExpect(status().isOk());
        escribir(500, 12, "/alerta menor 3500").andExpect(status().isOk());

        assertThat(respuestasA(12)).isEqualTo(1);
        assertThat(contar("alertas")).isEqualTo(1);
    }

    @Test
    void guardaLaAlertaConSuNumero() throws Exception {
        escribir(13, "/alerta menor 3.500").andExpect(status().isOk());

        respuestaContiene(13, "Alerta 1: te aviso cuando el dólar baje de $3.500,00");
        assertThat(db.sql("SELECT tipo FROM alertas WHERE chat_id = 13 AND numero = 1").query(String.class).single()).isEqualTo("MENOR");
    }

    @Test
    void noDejaPasarDeCincoAlertasYElMensajeQuedaAnotado() throws Exception {
        for (int i = 0; i < 5; i++) {
            escribir(14, "/alerta mayor " + (3600 + i)).andExpect(status().isOk());
        }
        escribir(900, 14, "/alerta mayor 3700").andExpect(status().isOk());

        respuestaContiene(14, "Ya tienes 5 alertas");
        assertThat(contar("alertas")).isEqualTo(5);
        assertThat(db.sql("SELECT count(*) FROM mensajes_procesados WHERE update_id = 900").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void muchasAlertasAlMismoTiempoNoPasanDelLimite() throws Exception {
        for (long chat = 150; chat < 160; chat++) {
            escribir(chat, "/start");
            enviarAlMismoTiempo(chat, 12);

            assertThat(db.sql("SELECT numero FROM alertas WHERE chat_id = :chat ORDER BY numero")
                    .param("chat", chat).query(Integer.class).list())
                    .as("alertas del chat %d", chat)
                    .containsExactly(1, 2, 3, 4, 5);
        }
    }

    private void enviarAlMismoTiempo(long chat, int cuantas) throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(cuantas);
        CountDownLatch salida = new CountDownLatch(1);
        List<Future<?>> tareas = new ArrayList<>();
        for (int i = 0; i < cuantas; i++) {
            long id = SIGUIENTE_ID.incrementAndGet();
            tareas.add(hilos.submit(() -> {
                salida.await();
                return bot.procesar(new Actualizacion(id, new Actualizacion.Mensaje(
                        new Actualizacion.Chat(chat, "private"), new Actualizacion.Remitente("Ana"), "/alerta menor 3400")));
            }));
        }
        salida.countDown();
        for (Future<?> tarea : tareas) {
            tarea.get();
        }
        hilos.shutdown();
    }

    @Test
    void nadiePuedeBorrarLaAlertaDeOtraPersona() throws Exception {
        escribir(16, "/alerta menor 3500");
        escribir(17, "/borrar 1").andExpect(status().isOk());

        respuestaContiene(17, "No tienes una alerta con el número 1");
        assertThat(db.sql("SELECT count(*) FROM alertas WHERE chat_id = 16").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void losNumerosNoCambianAlBorrar() throws Exception {
        escribir(18, "/alerta menor 3500");
        escribir(18, "/alerta mayor 3600");
        escribir(18, "/borrar 1");
        escribir(18, "/alerta mayor 3700");
        escribir(18, "/alertas");

        respuestaContiene(18, "Borré la alerta 1.");
        respuestaContiene(18, "2. Cuando suba de $3.600,00\n3. Cuando suba de $3.700,00");
    }

    @Test
    void hoyTraeLaTrmYLaGuarda() throws Exception {
        externo.stubFor(get(urlPathEqualTo(TRM)).willReturn(okJson("""
                [{"valor":"3507.07","unidad":"COP","vigenciadesde":"2026-12-12T00:00:00.000","vigenciahasta":"2026-12-14T00:00:00.000"},
                 {"valor":"3530.93","unidad":"COP","vigenciadesde":"2026-12-11T00:00:00.000","vigenciahasta":"2026-12-11T00:00:00.000"}]""")));

        escribir(19, "/hoy").andExpect(status().isOk());

        respuestaContiene(19, "Dólar hoy (TRM): $3.507,07\nBajó $23,86");
        assertThat(contar("trm")).isEqualTo(2);
    }

    @Test
    void siLaTrmNoRespondeLoDiceEnVezDeCallarse() throws Exception {
        externo.stubFor(get(urlPathEqualTo(TRM)).willReturn(aResponse().withStatus(503)));

        escribir(20, "/hoy").andExpect(status().isOk());

        respuestaContiene(20, "No pude traer la TRM");
        assertThat(contar("mensajes_procesados")).isEqualTo(1);
    }

    @Test
    void enUnGrupoSoloExplicaQueFuncionaEnPrivado() throws Exception {
        enviarWebhook(mensaje(SIGUIENTE_ID.incrementAndGet(), -21, "group", "/alerta menor 3500"), SECRETO).andExpect(status().isOk());
        enviarWebhook(mensaje(SIGUIENTE_ID.incrementAndGet(), -21, "group", "hola a todos"), SECRETO).andExpect(status().isOk());

        respuestaContiene(-21, "Solo funciono en chats privados");
        assertThat(respuestasA(-21)).isEqualTo(1);
        assertThat(contar("usuarios")).isZero();
        assertThat(contar("alertas")).isZero();
    }

    @Test
    void siTelegramFallaAlResponderElMensajeIgualQuedaProcesado() throws Exception {
        externo.stubFor(post(urlEqualTo(ENVIAR)).willReturn(aResponse().withStatus(500)));

        escribir(700, 22, "/alerta menor 3500").andExpect(status().isOk());
        escribir(700, 22, "/alerta menor 3500").andExpect(status().isOk());

        assertThat(contar("alertas")).isEqualTo(1);
        assertThat(respuestasA(22)).isEqualTo(1);
    }

    @Test
    void ignoraLosMensajesSinTexto() throws Exception {
        enviarWebhook("""
                {"update_id": 800, "message": {"chat": {"id": 23, "type": "private"}, "sticker": {"file_id": "x"}}}""", SECRETO)
                .andExpect(status().isOk());

        assertThat(respuestasA(23)).isZero();
        assertThat(contar("mensajes_procesados")).isZero();
    }
}
