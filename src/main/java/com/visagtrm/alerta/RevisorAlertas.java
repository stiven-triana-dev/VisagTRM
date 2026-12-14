package com.visagtrm.alerta;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.visagtrm.bot.Formato;
import com.visagtrm.bot.RepositorioBot;
import com.visagtrm.mensajeria.MensajeSaliente;
import com.visagtrm.mensajeria.Mensajeria;
import com.visagtrm.trm.ClienteTrm;
import com.visagtrm.trm.SeleccionTrm;
import com.visagtrm.trm.Trm;

@Service
public class RevisorAlertas {

    public record Resultado(Trm trm, int alertasRevisadas, int avisosNuevos, int avisosReenviados, int sinEncolar) {
    }

    private final ClienteTrm clienteTrm;
    private final RepositorioBot repositorioBot;
    private final RepositorioAvisos avisos;
    private final Mensajeria mensajeria;
    private final Clock reloj;
    private final Duration reenviarDespues;
    private final TransactionTemplate transaccion;

    public RevisorAlertas(
            ClienteTrm clienteTrm,
            RepositorioBot repositorioBot,
            RepositorioAvisos avisos,
            Mensajeria mensajeria,
            Clock reloj,
            @Value("${bot.reenviar-pendientes-despues-de}") Duration reenviarDespues,
            PlatformTransactionManager transacciones) {
        this.clienteTrm = clienteTrm;
        this.repositorioBot = repositorioBot;
        this.avisos = avisos;
        this.mensajeria = mensajeria;
        this.reloj = reloj;
        this.reenviarDespues = reenviarDespues;
        this.transaccion = new TransactionTemplate(transacciones);
    }

    public Resultado revisar() {
        List<MensajeSaliente> antiguos = avisos.pendientesAntiguos(reenviarDespues);
        List<Trm> trms = SeleccionTrm.hastaHoy(clienteTrm.ultimas(3), LocalDate.now(reloj));
        Trm vigente = trms.getFirst();

        record Revision(int revisadas, List<MensajeSaliente> nuevos) {
        }
        Revision revision = transaccion.execute(estado -> {
            repositorioBot.guardarTrm(trms);
            List<MensajeSaliente> nuevos = new ArrayList<>();
            List<RepositorioAvisos.AlertaActiva> alertas = avisos.alertasParaRevisar();
            for (RepositorioAvisos.AlertaActiva activa : alertas) {
                Alerta alerta = new Alerta(activa.tipo(), activa.umbral());
                if (alerta.debeAvisar(activa.ultimoValor(), vigente.valor())) {
                    String texto = textoAviso(activa, vigente);
                    avisos.crearAviso(activa, vigente.desde(), texto)
                            .ifPresent(id -> nuevos.add(new MensajeSaliente(activa.chatId(), texto, id)));
                }
                avisos.actualizarUltimoValor(activa.id(), vigente.valor());
            }
            return new Revision(alertas.size(), nuevos);
        });

        int sinEncolar = 0;
        for (MensajeSaliente mensaje : revision.nuevos()) {
            sinEncolar += mensajeria.encolar(mensaje) ? 0 : 1;
        }
        for (MensajeSaliente mensaje : antiguos) {
            sinEncolar += mensajeria.encolar(mensaje) ? 0 : 1;
        }
        return new Resultado(vigente, revision.revisadas(), revision.nuevos().size(), antiguos.size(), sinEncolar);
    }

    static String textoAviso(RepositorioAvisos.AlertaActiva alerta, Trm vigente) {
        String cruce = alerta.tipo() == TipoAlerta.MENOR ? "bajó de " : "subió de ";
        return "Alerta " + alerta.numero() + ": el dólar " + cruce + Formato.pesos(alerta.umbral())
                + ". TRM vigente: " + Formato.pesos(vigente.valor())
                + ", hasta el " + Formato.fecha(vigente.hasta()) + ".";
    }
}
