package com.visagtrm.trm;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.stubbing.Scenario;

class ClienteTrmTest {

    private static final String RUTA = "/resource/32sa-8pi3.json";
    private static final String HOY = """
            {"valor":"3507.07","unidad":"COP","vigenciadesde":"2026-12-12T00:00:00.000","vigenciahasta":"2026-12-14T00:00:00.000"}""";
    private static final String AYER = """
            {"valor":"3530.93","unidad":"COP","vigenciadesde":"2026-12-11T00:00:00.000","vigenciahasta":"2026-12-11T00:00:00.000"}""";
    private static final String ANTEAYER = """
            {"valor":"3541.20","unidad":"COP","vigenciadesde":"2026-12-10T00:00:00.000","vigenciahasta":"2026-12-10T00:00:00.000"}""";

    @RegisterExtension
    static WireMockExtension api = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    private final List<Duration> pausas = new ArrayList<>();

    @AfterEach
    void limpiarInterrupcion() {
        Thread.interrupted();
    }

    private ClienteTrm cliente() {
        return cliente(api.baseUrl() + RUTA, Duration.ofSeconds(2));
    }

    private ClienteTrm cliente(String url, Duration tiempoRespuesta) {
        return new ClienteTrm(
                ConfiguracionTrm.crearHttp(url, Duration.ofSeconds(1), tiempoRespuesta),
                3,
                Duration.ofSeconds(1),
                pausas::add);
    }

    @Test
    void traeLaTrmVigenteYPideSoloUna() {
        api.stubFor(get(urlPathEqualTo(RUTA)).willReturn(okJson("[" + HOY + "]")));

        Trm trm = cliente().vigente();

        assertThat(trm.valor()).isEqualByComparingTo("3507.07");
        assertThat(trm.desde()).isEqualTo(LocalDate.of(2026, 12, 12));
        assertThat(trm.hasta()).isEqualTo(LocalDate.of(2026, 12, 14));
        api.verify(1, getRequestedFor(urlPathEqualTo(RUTA))
                .withQueryParam("$order", equalTo("vigenciadesde DESC"))
                .withQueryParam("$limit", equalTo("1")));
    }

    @Test
    void traeLasUltimasEnOrdenDeLaMasNueva() {
        api.stubFor(get(urlPathEqualTo(RUTA)).willReturn(okJson("[" + HOY + "," + AYER + "," + ANTEAYER + "]")));

        List<Trm> trms = cliente().ultimas(3);

        assertThat(trms).extracting(Trm::desde).containsExactly(
                LocalDate.of(2026, 12, 12), LocalDate.of(2026, 12, 11), LocalDate.of(2026, 12, 10));
        api.verify(getRequestedFor(urlPathEqualTo(RUTA)).withQueryParam("$limit", equalTo("3")));
    }

    @Test
    void reintentaSiElServidorFallaUnaVez() {
        api.stubFor(get(urlPathEqualTo(RUTA)).inScenario("falla").whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse().withStatus(500)).willSetStateTo("recuperado"));
        api.stubFor(get(urlPathEqualTo(RUTA)).inScenario("falla").whenScenarioStateIs("recuperado")
                .willReturn(okJson("[" + HOY + "]")));

        assertThat(cliente().vigente().valor()).isEqualByComparingTo("3507.07");
        api.verify(2, getRequestedFor(urlPathEqualTo(RUTA)));
        assertThat(pausas).containsExactly(Duration.ofSeconds(1));
    }

    @Test
    void esperaElDobleEntreIntentosYSeRindeAlTercero() {
        api.stubFor(get(urlPathEqualTo(RUTA)).willReturn(aResponse().withStatus(503)));

        assertThatThrownBy(() -> cliente().vigente())
                .isInstanceOf(TrmNoDisponibleException.class)
                .hasMessageContaining("después de 3 intentos");
        api.verify(3, getRequestedFor(urlPathEqualTo(RUTA)));
        assertThat(pausas).containsExactly(Duration.ofSeconds(1), Duration.ofSeconds(2));
    }

    @Test
    void reintentaSiLaApiPideEsperar() {
        api.stubFor(get(urlPathEqualTo(RUTA)).inScenario("limite").whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse().withStatus(429)).willSetStateTo("libre"));
        api.stubFor(get(urlPathEqualTo(RUTA)).inScenario("limite").whenScenarioStateIs("libre")
                .willReturn(okJson("[" + HOY + "]")));

        assertThat(cliente().vigente().valor()).isEqualByComparingTo("3507.07");
        api.verify(2, getRequestedFor(urlPathEqualTo(RUTA)));
    }

    @Test
    void noReintentaUnErrorDelCliente() {
        api.stubFor(get(urlPathEqualTo(RUTA)).willReturn(aResponse().withStatus(404)));

        assertThatThrownBy(() -> cliente().vigente())
                .isInstanceOf(TrmNoDisponibleException.class)
                .hasMessageContaining("respondió con un error");
        api.verify(1, getRequestedFor(urlPathEqualTo(RUTA)));
        assertThat(pausas).isEmpty();
    }

    @Test
    void cortaLaEsperaSiLaApiTardaDemasiado() {
        api.stubFor(get(urlPathEqualTo(RUTA)).willReturn(okJson("[" + HOY + "]").withFixedDelay(1500)));

        assertThatThrownBy(() -> cliente(api.baseUrl() + RUTA, Duration.ofMillis(200)).vigente())
                .isInstanceOf(TrmNoDisponibleException.class)
                .hasMessageContaining("después de 3 intentos");
        api.verify(3, getRequestedFor(urlPathEqualTo(RUTA)));
    }

    @Test
    void reintentaSiNoHayConexion() {
        assertThatThrownBy(() -> cliente("http://localhost:1" + RUTA, Duration.ofSeconds(1)).vigente())
                .isInstanceOf(TrmNoDisponibleException.class)
                .hasMessageContaining("después de 3 intentos");
        assertThat(pausas).hasSize(2);
    }

    @Test
    void avisaSiLaApiNoDevuelveDatos() {
        api.stubFor(get(urlPathEqualTo(RUTA)).willReturn(okJson("[]")));

        assertThatThrownBy(() -> cliente().vigente())
                .isInstanceOf(TrmNoDisponibleException.class)
                .hasMessageContaining("no devolvió datos");
    }

    @Test
    void noReintentaUnaRespuestaQueNoEsJson() {
        api.stubFor(get(urlPathEqualTo(RUTA)).willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json").withBody("<html>mantenimiento</html>")));

        assertThatThrownBy(() -> cliente().vigente()).isInstanceOf(TrmNoDisponibleException.class);
        api.verify(1, getRequestedFor(urlPathEqualTo(RUTA)));
    }

    @Test
    void rechazaUnaTrmEnOtraMoneda() {
        api.stubFor(get(urlPathEqualTo(RUTA)).willReturn(okJson("[" + HOY.replace("COP", "USD") + "]")));

        assertThatThrownBy(() -> cliente().vigente())
                .isInstanceOf(TrmNoDisponibleException.class)
                .hasMessageContaining("otra moneda: USD");
    }

    @Test
    void rechazaUnValorQueNoEsNumero() {
        api.stubFor(get(urlPathEqualTo(RUTA)).willReturn(okJson("[" + HOY.replace("3507.07", "tres mil") + "]")));

        assertThatThrownBy(() -> cliente().vigente())
                .isInstanceOf(TrmNoDisponibleException.class)
                .hasMessageContaining("formato");
    }

    @Test
    void rechazaUnValorQueNoEsPositivo() {
        api.stubFor(get(urlPathEqualTo(RUTA)).willReturn(okJson("[" + HOY.replace("3507.07", "-1") + "]")));

        assertThatThrownBy(() -> cliente().vigente())
                .isInstanceOf(TrmNoDisponibleException.class)
                .hasMessageContaining("no es positiva");
    }

    @Test
    void rechazaUnaVigenciaAlReves() {
        api.stubFor(get(urlPathEqualTo(RUTA)).willReturn(okJson("[" + HOY.replace("2026-12-14", "2026-12-01") + "]")));

        assertThatThrownBy(() -> cliente().vigente())
                .isInstanceOf(TrmNoDisponibleException.class)
                .hasMessageContaining("al revés");
    }

    @Test
    void rechazaUnaTrmIncompleta() {
        api.stubFor(get(urlPathEqualTo(RUTA)).willReturn(okJson("[{\"valor\":\"3507.07\",\"unidad\":\"COP\"}]")));

        assertThatThrownBy(() -> cliente().vigente())
                .isInstanceOf(TrmNoDisponibleException.class)
                .hasMessageContaining("incompleta");
    }

    @Test
    void limitaCuantosDiasSePuedenPedir() {
        assertThatThrownBy(() -> cliente().ultimas(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cliente().ultimas(ClienteTrm.MAXIMO_DIAS + 1)).isInstanceOf(IllegalArgumentException.class);
        api.verify(0, getRequestedFor(urlPathEqualTo(RUTA)));
    }

    @Test
    void exigeAlMenosUnIntento() {
        assertThatThrownBy(() -> new ClienteTrm(null, 0, Duration.ZERO, Pausa.real()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void siInterrumpenLaEsperaNoSigueIntentando() {
        api.stubFor(get(urlPathEqualTo(RUTA)).willReturn(aResponse().withStatus(500)));
        ClienteTrm interrumpido = new ClienteTrm(
                ConfiguracionTrm.crearHttp(api.baseUrl() + RUTA, Duration.ofSeconds(1), Duration.ofSeconds(1)),
                3,
                Duration.ofSeconds(1),
                tiempo -> {
                    throw new InterruptedException();
                });

        assertThatThrownBy(interrumpido::vigente)
                .isInstanceOf(TrmNoDisponibleException.class)
                .hasMessageContaining("interrumpió");
        assertThat(Thread.currentThread().isInterrupted()).isTrue();
        api.verify(1, getRequestedFor(urlPathEqualTo(RUTA)));
    }
}
