package com.visagtrm.alerta;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.visagtrm.mensajeria.MensajeSaliente;

@Repository
public class RepositorioAvisos {

    public record AlertaActiva(long id, long chatId, int numero, TipoAlerta tipo, BigDecimal umbral, BigDecimal ultimoValor) {
    }

    private final JdbcClient db;

    public RepositorioAvisos(JdbcClient db) {
        this.db = db;
    }

    public List<AlertaActiva> alertasParaRevisar() {
        return db.sql("SELECT id, chat_id, numero, tipo, umbral, ultimo_valor FROM alertas ORDER BY id FOR UPDATE")
                .query((fila, n) -> new AlertaActiva(
                        fila.getLong("id"),
                        fila.getLong("chat_id"),
                        fila.getInt("numero"),
                        TipoAlerta.valueOf(fila.getString("tipo")),
                        fila.getBigDecimal("umbral"),
                        fila.getBigDecimal("ultimo_valor")))
                .list();
    }

    public void actualizarUltimoValor(long alertaId, BigDecimal valor) {
        db.sql("UPDATE alertas SET ultimo_valor = :valor WHERE id = :id")
                .param("valor", valor)
                .param("id", alertaId)
                .update();
    }

    public Optional<Long> crearAviso(AlertaActiva alerta, LocalDate trmDesde, String texto) {
        return db.sql("""
                INSERT INTO avisos (alerta_id, trm_desde, chat_id, texto) VALUES (:alerta, :desde, :chat, :texto)
                ON CONFLICT (alerta_id, trm_desde) DO NOTHING
                RETURNING id
                """)
                .param("alerta", alerta.id())
                .param("desde", trmDesde)
                .param("chat", alerta.chatId())
                .param("texto", texto)
                .query(Long.class)
                .optional();
    }

    public List<MensajeSaliente> pendientesAntiguos(Duration antiguedad) {
        return db.sql("""
                SELECT id, chat_id, texto FROM avisos
                WHERE estado = 'PENDIENTE' AND creado_en < now() - make_interval(secs => :segundos)
                ORDER BY id
                """)
                .param("segundos", antiguedad.toSeconds())
                .query((fila, n) -> new MensajeSaliente(fila.getLong("chat_id"), fila.getString("texto"), fila.getLong("id")))
                .list();
    }

    public boolean yaEnviado(long avisoId) {
        return db.sql("SELECT estado = 'ENVIADO' FROM avisos WHERE id = :id")
                .param("id", avisoId)
                .query(Boolean.class)
                .optional()
                .orElse(true);
    }

    public void marcarEnviado(long avisoId) {
        db.sql("UPDATE avisos SET estado = 'ENVIADO', enviado_en = now() WHERE id = :id AND estado = 'PENDIENTE'")
                .param("id", avisoId)
                .update();
    }
}
