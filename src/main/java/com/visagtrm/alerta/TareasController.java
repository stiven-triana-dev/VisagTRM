package com.visagtrm.alerta;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.visagtrm.trm.TrmNoDisponibleException;

@RestController
public class TareasController {

    public static final String ENCABEZADO_CLAVE = "X-Clave-Tareas";

    private final RevisorAlertas revisor;
    private final byte[] clave;

    public TareasController(RevisorAlertas revisor, @Value("${bot.clave-tareas}") String clave) {
        this.revisor = revisor;
        this.clave = clave == null ? new byte[0] : clave.getBytes(StandardCharsets.UTF_8);
    }

    @PostMapping("/tareas/revisar")
    public ResponseEntity<Map<String, Object>> revisar(
            @RequestHeader(name = ENCABEZADO_CLAVE, required = false) String recibida,
            @RequestParam(name = "detalle", defaultValue = "no") String detalle) {
        if (clave.length == 0 || recibida == null || !MessageDigest.isEqual(clave, recibida.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        try {
            RevisorAlertas.Resultado resultado = revisor.revisar();
            if (!"si".equals(detalle)) {
                return ResponseEntity.noContent().build();
            }
            return ResponseEntity.ok(Map.of(
                    "trm", resultado.trm().valor(),
                    "vigenteDesde", resultado.trm().desde().toString(),
                    "alertasRevisadas", resultado.alertasRevisadas(),
                    "avisosNuevos", resultado.avisosNuevos(),
                    "avisosReenviados", resultado.avisosReenviados(),
                    "sinEncolar", resultado.sinEncolar(),
                    "tiemposMs", resultado.tiemposMs()));
        } catch (TrmNoDisponibleException e) {
            if (!"si".equals(detalle)) {
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
            }
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", "No se pudo traer la TRM"));
        }
    }
}
