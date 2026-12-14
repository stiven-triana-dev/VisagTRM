package com.visagtrm.bot;

import java.util.List;
import java.util.OptionalInt;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.visagtrm.alerta.Alerta;
import com.visagtrm.alerta.TipoAlerta;
import com.visagtrm.trm.Trm;

@Repository
public class RepositorioBot {

    public static final int MAXIMO_ALERTAS = 5;

    private final JdbcClient db;

    public RepositorioBot(JdbcClient db) {
        this.db = db;
    }

    public boolean marcarMensaje(long updateId) {
        return db.sql("INSERT INTO mensajes_procesados (update_id) VALUES (:id) ON CONFLICT DO NOTHING")
                .param("id", updateId)
                .update() == 1;
    }

    public void asegurarUsuario(long chatId, String nombre) {
        db.sql("""
                INSERT INTO usuarios (chat_id, nombre) VALUES (:chat, :nombre)
                ON CONFLICT (chat_id) DO UPDATE SET nombre = EXCLUDED.nombre
                """)
                .param("chat", chatId)
                .param("nombre", nombre)
                .update();
    }

    public OptionalInt crearAlerta(long chatId, Alerta alerta) {
        db.sql("SELECT chat_id FROM usuarios WHERE chat_id = :chat FOR UPDATE")
                .param("chat", chatId)
                .query(Long.class)
                .single();
        long actuales = db.sql("SELECT count(*) FROM alertas WHERE chat_id = :chat")
                .param("chat", chatId)
                .query(Long.class)
                .single();
        if (actuales >= MAXIMO_ALERTAS) {
            return OptionalInt.empty();
        }
        int numero = db.sql("""
                UPDATE usuarios SET siguiente_numero = siguiente_numero + 1
                WHERE chat_id = :chat
                RETURNING siguiente_numero - 1
                """)
                .param("chat", chatId)
                .query(Integer.class)
                .single();
        db.sql("INSERT INTO alertas (chat_id, numero, tipo, umbral) VALUES (:chat, :numero, :tipo, :umbral)")
                .param("chat", chatId)
                .param("numero", numero)
                .param("tipo", alerta.tipo().name())
                .param("umbral", alerta.umbral())
                .update();
        return OptionalInt.of(numero);
    }

    public List<AlertaGuardada> alertasDe(long chatId) {
        return db.sql("SELECT numero, tipo, umbral FROM alertas WHERE chat_id = :chat ORDER BY numero")
                .param("chat", chatId)
                .query((fila, n) -> new AlertaGuardada(
                        fila.getInt("numero"),
                        TipoAlerta.valueOf(fila.getString("tipo")),
                        fila.getBigDecimal("umbral")))
                .list();
    }

    public boolean borrarAlerta(long chatId, int numero) {
        return db.sql("DELETE FROM alertas WHERE chat_id = :chat AND numero = :numero")
                .param("chat", chatId)
                .param("numero", numero)
                .update() == 1;
    }

    public void guardarTrm(List<Trm> trms) {
        for (Trm trm : trms) {
            db.sql("""
                    INSERT INTO trm (desde, hasta, valor) VALUES (:desde, :hasta, :valor)
                    ON CONFLICT (desde) DO UPDATE SET hasta = EXCLUDED.hasta, valor = EXCLUDED.valor
                    """)
                    .param("desde", trm.desde())
                    .param("hasta", trm.hasta())
                    .param("valor", trm.valor())
                    .update();
        }
    }
}
