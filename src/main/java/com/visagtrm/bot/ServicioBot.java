package com.visagtrm.bot;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.visagtrm.alerta.Alerta;
import com.visagtrm.telegram.Actualizacion;
import com.visagtrm.trm.SeleccionTrm;
import com.visagtrm.trm.Trm;
import com.visagtrm.trm.TrmEnCache;
import com.visagtrm.trm.TrmNoDisponibleException;

@Service
public class ServicioBot {

    private final RepositorioBot repositorio;
    private final TrmEnCache trm;
    private final LimiteMensajes limite;
    private final Clock reloj;
    private final TransactionTemplate transaccion;

    public ServicioBot(RepositorioBot repositorio, TrmEnCache trm, LimiteMensajes limite, Clock reloj,
            PlatformTransactionManager transacciones) {
        this.repositorio = repositorio;
        this.trm = trm;
        this.limite = limite;
        this.reloj = reloj;
        this.transaccion = new TransactionTemplate(transacciones);
    }

    public Optional<Respuesta> procesar(Actualizacion actualizacion) {
        Actualizacion.Mensaje mensaje = actualizacion.mensaje();
        if (mensaje == null || mensaje.chat() == null || mensaje.texto() == null) {
            return Optional.empty();
        }
        long chatId = mensaje.chat().id();
        String nombre = mensaje.remitente() == null ? null : mensaje.remitente().nombre();
        Comando comando = LectorComandos.leer(mensaje.texto());

        Paso paso = transaccion.execute(estado -> {
            if (!repositorio.marcarMensaje(actualizacion.id())) {
                return Paso.IGNORAR;
            }
            if (!mensaje.chat().esPrivado()) {
                return mensaje.texto().startsWith("/") ? Paso.responder(Textos.SOLO_PRIVADO) : Paso.IGNORAR;
            }
            LimiteMensajes.Decision decision = limite.revisar(chatId);
            if (decision == LimiteMensajes.Decision.IGNORAR) {
                return Paso.IGNORAR;
            }
            if (decision == LimiteMensajes.Decision.AVISAR) {
                return Paso.responder(Textos.MUY_RAPIDO);
            }
            repositorio.asegurarUsuario(chatId, nombre);
            return switch (comando) {
                case Comando.Hoy hoy -> Paso.CONSULTAR_TRM;
                case Comando.Historial historial -> Paso.CONSULTAR_TRM;
                default -> Paso.responder(ejecutar(comando, chatId, nombre));
            };
        });

        if (paso == Paso.IGNORAR) {
            return Optional.empty();
        }
        String texto = paso == Paso.CONSULTAR_TRM ? consultarTrm(comando) : paso.texto();
        return Optional.of(new Respuesta(chatId, texto));
    }

    private String ejecutar(Comando comando, long chatId, String nombre) {
        return switch (comando) {
            case Comando.Ayuda ayuda -> Textos.ayuda(nombre);
            case Comando.NuevaAlerta nueva -> crearAlerta(chatId, nueva);
            case Comando.ListarAlertas listar -> Textos.alertas(repositorio.alertasDe(chatId));
            case Comando.Borrar borrar -> repositorio.borrarAlerta(chatId, borrar.numero())
                    ? Textos.borrada(borrar.numero())
                    : Textos.noExiste(borrar.numero());
            case Comando.Invalido invalido -> invalido.motivo();
            case Comando.Desconocido desconocido -> Textos.desconocido(nombre);
            case Comando.Hoy hoy -> throw new IllegalStateException("La TRM se consulta fuera de la transacción");
            case Comando.Historial historial -> throw new IllegalStateException("La TRM se consulta fuera de la transacción");
        };
    }

    private String crearAlerta(long chatId, Comando.NuevaAlerta nueva) {
        Alerta alerta = new Alerta(nueva.tipo(), nueva.umbral());
        OptionalInt numero = repositorio.crearAlerta(chatId, alerta);
        return numero.isPresent() ? Textos.alertaCreada(numero.getAsInt(), alerta.tipo(), alerta.umbral()) : Textos.LIMITE;
    }

    private String consultarTrm(Comando comando) {
        try {
            if (comando instanceof Comando.Historial historial) {
                List<Trm> trms = SeleccionTrm.hastaHoy(trm.ultimas(historial.dias() + 2), LocalDate.now(reloj));
                guardar(trms);
                return Textos.historial(trms, historial.dias());
            }
            List<Trm> trms = SeleccionTrm.hastaHoy(trm.ultimas(3), LocalDate.now(reloj));
            guardar(trms);
            return Textos.hoy(trms);
        } catch (TrmNoDisponibleException e) {
            return Textos.SIN_TRM;
        }
    }

    private void guardar(List<Trm> trms) {
        transaccion.executeWithoutResult(estado -> repositorio.guardarTrm(trms));
    }

    private record Paso(String texto) {

        static final Paso IGNORAR = new Paso(null);
        static final Paso CONSULTAR_TRM = new Paso(null);

        static Paso responder(String texto) {
            return new Paso(texto);
        }
    }
}
