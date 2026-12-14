package com.visagtrm.bot;

import java.math.BigDecimal;

import com.visagtrm.alerta.TipoAlerta;

public record AlertaGuardada(int numero, TipoAlerta tipo, BigDecimal umbral) {
}
