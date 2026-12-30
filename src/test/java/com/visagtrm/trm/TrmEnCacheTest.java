package com.visagtrm.trm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class TrmEnCacheTest {

    private final ClienteTrm cliente = mock(ClienteTrm.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> valores = mock(ValueOperations.class);
    private TrmEnCache cache;

    private static final List<Trm> DE_LA_API = List.of(
            new Trm(new BigDecimal("3507.07"), LocalDate.of(2026, 12, 12), LocalDate.of(2026, 12, 14)),
            new Trm(new BigDecimal("3530.93"), LocalDate.of(2026, 12, 11), LocalDate.of(2026, 12, 11)),
            new Trm(new BigDecimal("3486.37"), LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 10)));

    @BeforeEach
    void preparar() {
        when(redis.opsForValue()).thenReturn(valores);
        cache = new TrmEnCache(cliente, redis, Duration.ofMinutes(30));
    }

    @Test
    void sinCacheConsultaLaApiYGuardaLoQueTrajo() {
        when(cliente.ultimas(anyInt())).thenReturn(DE_LA_API);

        assertThat(cache.ultimas(2)).containsExactlyElementsOf(DE_LA_API.subList(0, 2));
        verify(cliente).ultimas(TrmEnCache.GUARDADAS);
        verify(valores).set(eq(TrmEnCache.CLAVE),
                eq("2026-12-12|2026-12-14|3507.07;2026-12-11|2026-12-11|3530.93;2026-12-10|2026-12-10|3486.37"),
                eq(Duration.ofMinutes(30)));
    }

    @Test
    void conCacheNoLlamaALaApi() {
        when(valores.get(TrmEnCache.CLAVE)).thenReturn("2026-12-12|2026-12-14|3507.07;2026-12-11|2026-12-11|3530.93");

        List<Trm> trms = cache.ultimas(2);

        assertThat(trms).containsExactlyElementsOf(DE_LA_API.subList(0, 2));
        verify(cliente, never()).ultimas(anyInt());
    }

    @Test
    void siLaApiTeniaMenosDeCuarentaLaCacheYaTieneTodas() {
        when(valores.get(TrmEnCache.CLAVE)).thenReturn("2026-12-12|2026-12-14|3507.07");

        assertThat(cache.ultimas(3)).hasSize(1);
        verify(cliente, never()).ultimas(anyInt());
    }

    @Test
    void siLaCacheEstaLlenaPeroPidenMasVuelveAConsultar() {
        String llena = java.util.stream.IntStream.range(0, TrmEnCache.GUARDADAS)
                .mapToObj(i -> LocalDate.of(2026, 1, 1).plusDays(i) + "|" + LocalDate.of(2026, 1, 1).plusDays(i) + "|3500")
                .collect(java.util.stream.Collectors.joining(";"));
        when(valores.get(TrmEnCache.CLAVE)).thenReturn(llena);
        when(cliente.ultimas(anyInt())).thenReturn(DE_LA_API);

        cache.ultimas(TrmEnCache.GUARDADAS + 1);

        verify(cliente).ultimas(TrmEnCache.GUARDADAS + 1);
    }

    @Test
    void actualizarConsultaLaApiAunqueHayaCacheYGuardaLasCuarenta() {
        when(valores.get(TrmEnCache.CLAVE)).thenReturn("2026-12-10|2026-12-10|3486.37");
        when(cliente.ultimas(anyInt())).thenReturn(DE_LA_API);

        assertThat(cache.actualizar(2)).containsExactlyElementsOf(DE_LA_API.subList(0, 2));
        verify(cliente).ultimas(TrmEnCache.GUARDADAS);
        verify(valores).set(eq(TrmEnCache.CLAVE),
                eq("2026-12-12|2026-12-14|3507.07;2026-12-11|2026-12-11|3530.93;2026-12-10|2026-12-10|3486.37"),
                eq(Duration.ofMinutes(30)));
    }

    @Test
    void siRedisSeCaeActualizarDevuelveLoDeLaApi() {
        org.mockito.Mockito.doThrow(new RedisConnectionFailureException("caído"))
                .when(valores).set(anyString(), anyString(), any(Duration.class));
        when(cliente.ultimas(anyInt())).thenReturn(DE_LA_API);

        assertThat(cache.actualizar(3)).containsExactlyElementsOf(DE_LA_API);
    }

    @Test
    void siRedisSeCaeElBotSigueConLaApi() {
        when(valores.get(anyString())).thenThrow(new RedisConnectionFailureException("caído"));
        org.mockito.Mockito.doThrow(new RedisConnectionFailureException("caído"))
                .when(valores).set(anyString(), anyString(), any(Duration.class));
        when(cliente.ultimas(anyInt())).thenReturn(DE_LA_API);

        assertThat(cache.ultimas(1)).containsExactly(DE_LA_API.getFirst());
    }
}
