package com.visagtrm.trm;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class TrmEnCache {

    public static final String CLAVE = "trm:ultimas";
    public static final int GUARDADAS = 40;

    private static final Logger log = LoggerFactory.getLogger(TrmEnCache.class);

    private final ClienteTrm cliente;
    private final StringRedisTemplate redis;
    private final Duration duracion;

    public TrmEnCache(ClienteTrm cliente, StringRedisTemplate redis, @Value("${bot.cache-trm}") Duration duracion) {
        this.cliente = cliente;
        this.redis = redis;
        this.duracion = duracion;
    }

    public List<Trm> ultimas(int cantidad) {
        List<Trm> guardadas = leer();
        if (guardadas != null && (guardadas.size() >= cantidad || guardadas.size() < GUARDADAS)) {
            return guardadas.subList(0, Math.min(cantidad, guardadas.size()));
        }
        List<Trm> nuevas = traer(Math.max(cantidad, GUARDADAS));
        return nuevas.subList(0, Math.min(cantidad, nuevas.size()));
    }

    public List<Trm> actualizar(int cantidad) {
        List<Trm> nuevas = traer(GUARDADAS);
        return nuevas.subList(0, Math.min(cantidad, nuevas.size()));
    }

    private List<Trm> traer(int cantidad) {
        List<Trm> nuevas = cliente.ultimas(cantidad);
        escribir(nuevas);
        return nuevas;
    }

    private List<Trm> leer() {
        try {
            String texto = redis.opsForValue().get(CLAVE);
            return texto == null || texto.isBlank() ? null : convertir(texto);
        } catch (RuntimeException e) {
            log.warn("No se pudo leer la caché de la TRM: {}", e.getClass().getSimpleName());
            return null;
        }
    }

    private void escribir(List<Trm> trms) {
        try {
            String texto = trms.stream()
                    .map(trm -> trm.desde() + "|" + trm.hasta() + "|" + trm.valor().toPlainString())
                    .collect(Collectors.joining(";"));
            redis.opsForValue().set(CLAVE, texto, duracion);
        } catch (RuntimeException e) {
            log.warn("No se pudo guardar la caché de la TRM: {}", e.getClass().getSimpleName());
        }
    }

    private static List<Trm> convertir(String texto) {
        return Arrays.stream(texto.split(";"))
                .map(fila -> fila.split("\\|"))
                .map(partes -> new Trm(new BigDecimal(partes[2]), LocalDate.parse(partes[0]), LocalDate.parse(partes[1])))
                .toList();
    }
}
