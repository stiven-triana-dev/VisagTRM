package com.visagtrm.trm;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.function.Supplier;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

public class ClienteTrm {

    public static final int MAXIMO_DIAS = 60;

    private final RestClient http;
    private final int intentos;
    private final Duration esperaInicial;
    private final Pausa pausa;

    public ClienteTrm(RestClient http, int intentos, Duration esperaInicial, Pausa pausa) {
        if (intentos < 1) {
            throw new IllegalArgumentException("Debe haber al menos un intento");
        }
        this.http = http;
        this.intentos = intentos;
        this.esperaInicial = esperaInicial;
        this.pausa = pausa;
    }

    public Trm vigente() {
        return ultimas(1).getFirst();
    }

    public List<Trm> ultimas(int cantidad) {
        if (cantidad < 1 || cantidad > MAXIMO_DIAS) {
            throw new IllegalArgumentException("La cantidad debe estar entre 1 y " + MAXIMO_DIAS);
        }
        List<FilaTrm> filas = conReintentos(() -> http.get()
                .uri(uri -> uri
                        .queryParam("$order", "vigenciadesde DESC")
                        .queryParam("$limit", cantidad)
                        .build())
                .retrieve()
                .body(new ParameterizedTypeReference<List<FilaTrm>>() { }));
        if (filas == null || filas.isEmpty()) {
            throw new TrmNoDisponibleException("La API de la TRM no devolvió datos");
        }
        return filas.stream().map(ClienteTrm::convertir).toList();
    }

    private <T> T conReintentos(Supplier<T> consulta) {
        Duration espera = esperaInicial;
        for (int intento = 1; ; intento++) {
            try {
                return consulta.get();
            } catch (HttpServerErrorException | ResourceAccessException | HttpClientErrorException.TooManyRequests e) {
                if (intento >= intentos) {
                    throw new TrmNoDisponibleException("La API de la TRM no respondió después de " + intentos + " intentos", e);
                }
                dormir(espera);
                espera = espera.multipliedBy(2);
            } catch (RestClientException e) {
                throw new TrmNoDisponibleException("La API de la TRM respondió con un error", e);
            }
        }
    }

    private void dormir(Duration espera) {
        try {
            pausa.esperar(espera);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TrmNoDisponibleException("Se interrumpió la espera entre intentos", e);
        }
    }

    private static Trm convertir(FilaTrm fila) {
        if (fila.valor() == null || fila.vigenciadesde() == null || fila.vigenciahasta() == null) {
            throw new TrmNoDisponibleException("La API devolvió una TRM incompleta");
        }
        if (!"COP".equals(fila.unidad())) {
            throw new TrmNoDisponibleException("La API devolvió una TRM en otra moneda: " + fila.unidad());
        }
        try {
            BigDecimal valor = new BigDecimal(fila.valor());
            if (valor.signum() <= 0) {
                throw new TrmNoDisponibleException("La API devolvió una TRM que no es positiva");
            }
            LocalDate desde = LocalDateTime.parse(fila.vigenciadesde()).toLocalDate();
            LocalDate hasta = LocalDateTime.parse(fila.vigenciahasta()).toLocalDate();
            if (hasta.isBefore(desde)) {
                throw new TrmNoDisponibleException("La API devolvió una vigencia al revés");
            }
            return new Trm(valor, desde, hasta);
        } catch (NumberFormatException | DateTimeParseException e) {
            throw new TrmNoDisponibleException("La API devolvió una TRM con un formato que no se entiende", e);
        }
    }

    record FilaTrm(String valor, String unidad, String vigenciadesde, String vigenciahasta) {
    }
}
