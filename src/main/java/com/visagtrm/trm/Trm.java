package com.visagtrm.trm;

import java.math.BigDecimal;
import java.time.LocalDate;

public record Trm(BigDecimal valor, LocalDate desde, LocalDate hasta) {
}
