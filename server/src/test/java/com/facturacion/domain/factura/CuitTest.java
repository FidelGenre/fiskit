package com.facturacion.domain.factura;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CuitTest {

    @ParameterizedTest
    @ValueSource(longs = {20111111112L, 33693450239L, 30500010912L})
    void aceptaCuitsConDigitoVerificadorCorrecto(long cuit) {
        assertThat(Cuit.esValido(cuit)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(longs = {20111111113L, 33693450238L, 0L, 2011111111L, 100000000000L})
    void rechazaDigitoVerificadorIncorrectoOLongitudInvalida(long cuit) {
        assertThat(Cuit.esValido(cuit)).isFalse();
    }
}
