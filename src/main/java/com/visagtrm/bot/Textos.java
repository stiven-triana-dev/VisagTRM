package com.visagtrm.bot;

import java.math.BigDecimal;
import java.util.List;

import com.visagtrm.alerta.TipoAlerta;
import com.visagtrm.alerta.Variacion;
import com.visagtrm.trm.Trm;

public final class Textos {

    public static final String SOLO_PRIVADO = "Solo funciono en chats privados. Escríbeme directamente.";
    public static final String SIN_TRM = "No pude traer la TRM en este momento. Intenta de nuevo en unos minutos.";
    public static final String LIMITE = "Ya tienes " + RepositorioBot.MAXIMO_ALERTAS
            + " alertas, el máximo. Borra una con /borrar antes de crear otra.";
    public static final String MUY_RAPIDO = "Vas muy rápido. Espera un minuto y vuelve a escribirme.";
    public static final String SIN_ALERTAS = "No tienes alertas. Crea una así: /alerta menor 3500";

    private Textos() {
    }

    public static String ayuda(String nombre) {
        String saludo = nombre == null || nombre.isBlank() ? "Hola." : "Hola, " + nombre + ".";
        return saludo + " Soy VisagTRM: te digo cuánto está el dólar en Colombia (la TRM)"
                + " y te aviso cuando cruce el valor que elijas.\n\n"
                + "/hoy — la TRM vigente\n"
                + "/historial 7 — las últimas TRM\n"
                + "/alerta menor 3500 — avísame si baja de $3.500\n"
                + "/alerta mayor 3600 — avísame si sube de $3.600\n"
                + "/alertas — mis alertas\n"
                + "/borrar 2 — borrar la alerta 2\n\n"
                + "Los datos son de la Superintendencia Financiera, publicados en datos.gov.co.";
    }

    public static String desconocido(String nombre) {
        return "No entendí ese mensaje.\n\n" + ayuda(nombre);
    }

    public static String hoy(List<Trm> ultimas) {
        Trm vigente = ultimas.getFirst();
        StringBuilder texto = new StringBuilder("Dólar hoy (TRM): ").append(Formato.pesos(vigente.valor()));
        if (ultimas.size() > 1) {
            Variacion variacion = Variacion.entre(ultimas.get(1), vigente);
            texto.append('\n').append(cambio(variacion));
        }
        texto.append('\n');
        if (vigente.desde().equals(vigente.hasta())) {
            texto.append("Vigente el ").append(Formato.fecha(vigente.desde())).append('.');
        } else {
            texto.append("Vigente hasta el ").append(Formato.fecha(vigente.hasta())).append('.');
        }
        return texto.toString();
    }

    private static String cambio(Variacion variacion) {
        if (variacion.subio()) {
            return "Subió " + Formato.pesos(variacion.diferencia()) + " (+" + Formato.porcentaje(variacion.porcentaje()) + ") frente a la anterior.";
        }
        if (variacion.bajo()) {
            return "Bajó " + Formato.pesos(variacion.diferencia().negate()) + " (" + Formato.porcentaje(variacion.porcentaje()) + ") frente a la anterior.";
        }
        return "Sin cambio frente a la anterior.";
    }

    public static String historial(List<Trm> trms, int dias) {
        StringBuilder texto = new StringBuilder("Últimas ").append(Math.min(dias, trms.size())).append(" TRM:");
        for (int i = 0; i < Math.min(dias, trms.size()); i++) {
            Trm trm = trms.get(i);
            texto.append('\n').append(Formato.fechaCorta(trm.desde())).append(": ").append(Formato.pesos(trm.valor()));
            if (i + 1 < trms.size()) {
                Variacion variacion = Variacion.entre(trms.get(i + 1), trm);
                texto.append(variacion.subio() ? " ↑" : variacion.bajo() ? " ↓" : " =");
            }
        }
        return texto.toString();
    }

    public static String alertaCreada(int numero, TipoAlerta tipo, BigDecimal umbral) {
        return "Listo. Alerta " + numero + ": te aviso cuando el dólar " + condicion(tipo, umbral) + ".";
    }

    public static String alertas(List<AlertaGuardada> alertas) {
        if (alertas.isEmpty()) {
            return SIN_ALERTAS;
        }
        StringBuilder texto = new StringBuilder("Tus alertas:");
        for (AlertaGuardada alerta : alertas) {
            texto.append('\n').append(alerta.numero()).append(". Cuando ").append(condicion(alerta.tipo(), alerta.umbral()));
        }
        return texto.append("\n\nPara borrar una: /borrar ").append(alertas.getFirst().numero()).toString();
    }

    public static String borrada(int numero) {
        return "Borré la alerta " + numero + ".";
    }

    public static String noExiste(int numero) {
        return "No tienes una alerta con el número " + numero + ". Usa /alertas para ver tus números.";
    }

    private static String condicion(TipoAlerta tipo, BigDecimal umbral) {
        return (tipo == TipoAlerta.MENOR ? "baje de " : "suba de ") + Formato.pesos(umbral);
    }
}
