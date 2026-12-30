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
import static org.awaitility.Awaitility.await;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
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
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import com.visagtrm.alerta.TareasController;
import com.visagtrm.mensajeria.ConfiguracionColas;
import com.visagtrm.mensajeria.MensajeSaliente;
import com.visagtrm.telegram.Actualizacion;
import com.visagtrm.telegram.SecretoWebhook;
import com.visagtrm.telegram.WebhookController;
import com.visagtrm.trm.TrmEnCache;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class BotIntegracionTest {

    private static final String SECRETO = "secreto-de-prueba";
    private static final String CLAVE_TAREAS = "clave-de-tareas";
    private static final LocalDate HOY = LocalDate.now(ZoneId.of("America/Bogota"));
    private static final String TRM = "/resource/32sa-8pi3.json";
    private static final String ENVIAR = "/botTOKEN-DE-PRUEBA/sendMessage";
    private static final AtomicLong SIGUIENTE_ID = new AtomicLong(1000);

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:8-alpine").withExposedPorts(6379);

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbitmq = new RabbitMQContainer("rabbitmq:4-alpine");

    @RegisterExtension
    static WireMockExtension externo = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    @DynamicPropertySource
    static void configurar(DynamicPropertyRegistry registro) {
        registro.add("trm.url", () -> externo.baseUrl() + TRM);
        registro.add("trm.espera-inicial", () -> "1ms");
        registro.add("telegram.url", externo::baseUrl);
        registro.add("telegram.token", () -> "TOKEN-DE-PRUEBA");
        registro.add("telegram.secreto", () -> SECRETO);
        registro.add("bot.clave-tareas", () -> CLAVE_TAREAS);
        registro.add("spring.rabbitmq.listener.simple.retry.initial-interval", () -> "50ms");
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient db;

    @Autowired
    private ServicioBot bot;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private RabbitAdmin rabbitAdmin;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @BeforeEach
    void limpiar() {
        rabbitAdmin.purgeQueue(ConfiguracionColas.MENSAJES, false);
        rabbitAdmin.purgeQueue(ConfiguracionColas.FALLIDOS, false);
        redisTemplate.execute((RedisCallback<Object>) conexion -> {
            conexion.serverCommands().flushAll();
            return null;
        });
        db.sql("TRUNCATE avisos, alertas, usuarios, trm, mensajes_procesados").update();
        externo.stubFor(post(urlEqualTo(ENVIAR)).willReturn(okJson("{\"ok\":true}")));
    }

    private static String mensaje(long updateId, long chatId, String tipo, String texto) {
        return """
                {"update_id": %d, "message": {"message_id": 1, "date": 1781395200,
                 "chat": {"id": %d, "type": "%s"}, "from": {"id": %d, "first_name": "Ana"}, "text": "%s"}}
                """.formatted(updateId, chatId, tipo, chatId, texto);
    }

    private ResultActions escribir(long updateId, long chatId, String texto) throws Exception {
        return enviarWebhook(mensaje(updateId, chatId, "private", texto), SecretoWebhook.paraTelegram(SECRETO));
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

    private void esperarRespuestas(long chatId, int cuantas) {
        await().atMost(Duration.ofSeconds(10)).until(() -> respuestasA(chatId) >= cuantas);
        await().during(Duration.ofMillis(600)).atMost(Duration.ofSeconds(5)).until(() -> respuestasA(chatId) == cuantas);
    }

    private void respuestaContiene(long chatId, String texto) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> verificarRespuesta(chatId, texto));
    }

    private void verificarRespuesta(long chatId, String texto) {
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
        enviarWebhook(mensaje(2, 10, "private", "/start"), SECRETO).andExpect(status().isUnauthorized());

        assertThat(contar("mensajes_procesados")).isZero();
        assertThat(contar("usuarios")).isZero();
        await().during(Duration.ofMillis(500)).atMost(Duration.ofSeconds(3)).until(() -> respuestasA(10) == 0);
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

        esperarRespuestas(12, 1);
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
        enviarWebhook(mensaje(SIGUIENTE_ID.incrementAndGet(), -21, "group", "/alerta menor 3500"), SecretoWebhook.paraTelegram(SECRETO)).andExpect(status().isOk());
        enviarWebhook(mensaje(SIGUIENTE_ID.incrementAndGet(), -21, "group", "hola a todos"), SecretoWebhook.paraTelegram(SECRETO)).andExpect(status().isOk());

        respuestaContiene(-21, "Solo funciono en chats privados");
        esperarRespuestas(-21, 1);
        assertThat(contar("usuarios")).isZero();
        assertThat(contar("alertas")).isZero();
    }

    @Test
    void siTelegramFallaSiempreLaRespuestaTerminaEnFallidosSinRepetirCambios() throws Exception {
        externo.stubFor(post(urlEqualTo(ENVIAR)).willReturn(aResponse().withStatus(500)));

        escribir(700, 22, "/alerta menor 3500").andExpect(status().isOk());
        escribir(700, 22, "/alerta menor 3500").andExpect(status().isOk());

        esperarRespuestas(22, 3);
        Object fallido = await().atMost(Duration.ofSeconds(10))
                .until(() -> rabbitTemplate.receiveAndConvert(ConfiguracionColas.FALLIDOS), recibido -> recibido != null);
        assertThat(fallido).isInstanceOf(MensajeSaliente.class);
        assertThat(((MensajeSaliente) fallido).chatId()).isEqualTo(22);
        assertThat(contar("alertas")).isEqualTo(1);
    }

    @Test
    void siTelegramFallaDosVecesALaTerceraLlega() throws Exception {
        externo.stubFor(post(urlEqualTo(ENVIAR)).inScenario("inestable").whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse().withStatus(502)).willSetStateTo("otra"));
        externo.stubFor(post(urlEqualTo(ENVIAR)).inScenario("inestable").whenScenarioStateIs("otra")
                .willReturn(aResponse().withStatus(503)).willSetStateTo("bien"));
        externo.stubFor(post(urlEqualTo(ENVIAR)).inScenario("inestable").whenScenarioStateIs("bien")
                .willReturn(okJson("{\"ok\":true}")));

        escribir(24, "/start").andExpect(status().isOk());

        esperarRespuestas(24, 3);
        assertThat(rabbitTemplate.receive(ConfiguracionColas.FALLIDOS)).isNull();
    }

    @Test
    void elMensajeVeintiunoDelMinutoRecibeUnAvisoYLuegoNada() throws Exception {
        for (int i = 0; i < 22; i++) {
            escribir(25, "/ayuda").andExpect(status().isOk());
        }

        esperarRespuestas(25, 21);
        respuestaContiene(25, "Vas muy rápido");
    }

    @Test
    void laTrmSeGuardaEnCacheYNoSeVuelveAPedir() throws Exception {
        externo.stubFor(get(urlPathEqualTo(TRM)).willReturn(okJson(trms(fila("3507.07", HOY, HOY), fila("3530.93", HOY.minusDays(1), HOY.minusDays(1))))));

        escribir(26, "/hoy");
        escribir(26, "/historial 2");

        esperarRespuestas(26, 2);
        externo.verify(1, getRequestedFor(urlPathEqualTo(TRM)));
    }

    @Test
    void hoyNoMuestraLaTrmDeMananaAunqueYaEstePublicada() throws Exception {
        externo.stubFor(get(urlPathEqualTo(TRM)).willReturn(okJson(trms(
                fila("3600.00", HOY.plusDays(1), HOY.plusDays(1)),
                fila("3507.07", HOY, HOY),
                fila("3530.93", HOY.minusDays(1), HOY.minusDays(1))))));

        escribir(27, "/hoy");

        respuestaContiene(27, "Dólar hoy (TRM): $3.507,07");
    }

    @Test
    void laRevisionAvisaUnaSolaVezCuandoElDolarCruza() throws Exception {
        externo.stubFor(get(urlPathEqualTo(TRM)).willReturn(okJson(trms(fila("3498.75", HOY, HOY), fila("3530.93", HOY.minusDays(1), HOY.minusDays(1))))));
        escribir(28, "/alerta menor 3500");
        escribir(28, "/alerta mayor 3600");
        esperarRespuestas(28, 2);

        revisar("si").andExpect(status().isOk())
                .andExpect(jsonPath("$.tiemposMs.trm").isNumber())
                .andExpect(jsonPath("$.tiemposMs.transaccion").isNumber())
                .andExpect(jsonPath("$.tiemposMs.total").isNumber());
        revisar().andExpect(status().isNoContent())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(""));

        respuestaContiene(28, "Alerta 1: el dólar bajó de $3.500,00. TRM vigente: $3.498,75");
        esperarRespuestas(28, 3);
        await().atMost(Duration.ofSeconds(5)).until(() -> db.sql("SELECT estado FROM avisos").query(String.class).list(), estados -> estados.equals(List.of("ENVIADO")));
        assertThat(db.sql("SELECT ultimo_valor FROM alertas WHERE chat_id = 28 ORDER BY numero").query(java.math.BigDecimal.class).list())
                .allSatisfy(valor -> assertThat(valor).isEqualByComparingTo("3498.75"));
    }

    @Test
    void laRevisionDejaLaTrmEnCacheParaElBot() throws Exception {
        externo.stubFor(get(urlPathEqualTo(TRM)).willReturn(okJson(trms(fila("3507.07", HOY, HOY), fila("3530.93", HOY.minusDays(1), HOY.minusDays(1))))));

        revisar().andExpect(status().isNoContent());
        assertThat(redisTemplate.hasKey(TrmEnCache.CLAVE)).isTrue();
        escribir(30, "/hoy");

        respuestaContiene(30, "Dólar hoy (TRM): $3.507,07");
        externo.verify(1, getRequestedFor(urlPathEqualTo(TRM)));
    }

    @Test
    void laRevisionPideSuClave() throws Exception {
        mvc.perform(MockMvcRequestBuilders.post("/tareas/revisar")).andExpect(status().isUnauthorized());
        mvc.perform(MockMvcRequestBuilders.post("/tareas/revisar").header(TareasController.ENCABEZADO_CLAVE, "otra"))
                .andExpect(status().isUnauthorized());
        externo.verify(0, getRequestedFor(urlPathEqualTo(TRM)));
    }

    @Test
    void unAvisoQueQuedoPendienteSeReenviaEnLaSiguienteRevision() throws Exception {
        externo.stubFor(get(urlPathEqualTo(TRM)).willReturn(okJson(trms(fila("3498.75", HOY, HOY)))));
        db.sql("INSERT INTO usuarios (chat_id, nombre) VALUES (29, 'Ana')").update();
        db.sql("INSERT INTO alertas (chat_id, numero, tipo, umbral, ultimo_valor) VALUES (29, 1, 'MENOR', 3500, 3498.75)").update();
        db.sql("INSERT INTO trm (desde, hasta, valor) VALUES (:hoy, :hoy, 3498.75)").param("hoy", HOY).update();
        db.sql("""
                INSERT INTO avisos (alerta_id, trm_desde, chat_id, texto, creado_en)
                SELECT id, :hoy, 29, 'Alerta 1: aviso que no alcanzó a salir', now() - interval '20 minutes' FROM alertas WHERE chat_id = 29
                """).param("hoy", HOY).update();

        revisar().andExpect(status().isNoContent());

        respuestaContiene(29, "aviso que no alcanzó a salir");
        await().atMost(Duration.ofSeconds(5)).until(() -> db.sql("SELECT estado FROM avisos").query(String.class).single(), "ENVIADO"::equals);
    }

    private ResultActions revisar() throws Exception {
        return revisar("no");
    }

    private ResultActions revisar(String detalle) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.post("/tareas/revisar").param("detalle", detalle)
                .header(TareasController.ENCABEZADO_CLAVE, CLAVE_TAREAS));
    }

    private static String fila(String valor, LocalDate desde, LocalDate hasta) {
        return """
                {"valor":"%s","unidad":"COP","vigenciadesde":"%sT00:00:00.000","vigenciahasta":"%sT00:00:00.000"}"""
                .formatted(valor, desde, hasta);
    }

    private static String trms(String... filas) {
        return "[" + String.join(",", filas) + "]";
    }

    @Test
    void ignoraLosMensajesSinTexto() throws Exception {
        enviarWebhook("""
                {"update_id": 800, "message": {"chat": {"id": 23, "type": "private"}, "sticker": {"file_id": "x"}}}""", SecretoWebhook.paraTelegram(SECRETO))
                .andExpect(status().isOk());

        await().during(Duration.ofMillis(500)).atMost(Duration.ofSeconds(3)).until(() -> respuestasA(23) == 0);
        assertThat(contar("mensajes_procesados")).isZero();
    }
}
