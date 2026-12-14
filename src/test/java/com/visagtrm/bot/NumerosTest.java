package com.visagtrm.bot;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class NumerosTest {

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
            "3500; 3500",
            "3.500; 3500",
            "3500,50; 3500.50",
            "3.500,5; 3500.5",
            "3500.50; 3500.50",
            "$3.500; 3500",
            "$ 3.507,07; 3507.07",
            "12.000; 12000"
    })
    void entiendeLosNumerosComoSeEscribenEnColombia(String texto, String esperado) {
        assertThat(Numeros.leerPesos(texto)).hasValueSatisfying(valor -> assertThat(valor).isEqualByComparingTo(esperado));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"tres mil", "3,500", "35.00.0", "3500,505", "-3500", "3500.505", "3.50.0", "1e4"})
    void rechazaLoQueNoEsUnValorClaro(String texto) {
        assertThat(Numeros.leerPesos(texto)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"7, 7", " 30 , 30", "0, 0"})
    void leeEnteros(String texto, int esperado) {
        assertThat(Numeros.leerEntero(texto)).contains(esperado);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"-1", "2.5", "dos", "99999"})
    void rechazaEnterosRaros(String texto) {
        assertThat(Numeros.leerEntero(texto)).isEmpty();
    }
}
