package com.visagtrm.bot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class LimiteMensajesTest {

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> valores = mock(ValueOperations.class);
    private LimiteMensajes limite;

    @BeforeEach
    void preparar() {
        when(redis.opsForValue()).thenReturn(valores);
        limite = new LimiteMensajes(redis, 20);
    }

    @Test
    void elPrimerMensajeArrancaElMinuto() {
        when(valores.increment("limite:7")).thenReturn(1L);

        assertThat(limite.revisar(7)).isEqualTo(LimiteMensajes.Decision.PERMITIR);
        verify(redis).expire("limite:7", Duration.ofMinutes(1));
    }

    @Test
    void hastaVeintePasanSinVolverAPonerElPlazo() {
        when(valores.increment("limite:7")).thenReturn(20L);

        assertThat(limite.revisar(7)).isEqualTo(LimiteMensajes.Decision.PERMITIR);
        verify(redis, never()).expire(anyString(), org.mockito.ArgumentMatchers.any(Duration.class));
    }

    @Test
    void elVeintiunoRecibeUnAvisoYLosDemasSeIgnoran() {
        when(valores.increment("limite:7")).thenReturn(21L, 22L);

        assertThat(limite.revisar(7)).isEqualTo(LimiteMensajes.Decision.AVISAR);
        assertThat(limite.revisar(7)).isEqualTo(LimiteMensajes.Decision.IGNORAR);
    }

    @Test
    void siRedisSeCaeDejaPasar() {
        when(valores.increment(anyString())).thenThrow(new RedisConnectionFailureException("caído"));

        assertThat(limite.revisar(7)).isEqualTo(LimiteMensajes.Decision.PERMITIR);
    }
}
