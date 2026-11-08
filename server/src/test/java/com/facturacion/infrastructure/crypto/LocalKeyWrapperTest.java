package com.facturacion.infrastructure.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.facturacion.infrastructure.crypto.KeyWrapper.DekEnvuelta;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class LocalKeyWrapperTest {

    private static final String KEK = Base64.getEncoder().encodeToString(new byte[32]);

    private final LocalKeyWrapper wrapper =
            new LocalKeyWrapper(new AesGcmCipher(), new CryptoProperties("v1", KEK, KEK));

    @Test
    void envuelveYDesenvuelveLaDek() {
        byte[] dek = new byte[32];
        dek[0] = 7;

        DekEnvuelta envuelta = wrapper.envolver(dek);

        assertThat(envuelta.kekId()).isEqualTo("v1");
        assertThat(envuelta.valor()).isNotEqualTo(dek);
        assertThat(wrapper.desenvolver(envuelta.valor(), "v1")).isEqualTo(dek);
    }

    @Test
    void fallaConUnaKekQueNoEstaConfigurada() {
        DekEnvuelta envuelta = wrapper.envolver(new byte[32]);

        assertThatThrownBy(() -> wrapper.desenvolver(envuelta.valor(), "v0"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("v0");
    }

    @Test
    void noAceptaUnaKekQueNoSeaDe256Bits() {
        String corta = Base64.getEncoder().encodeToString(new byte[16]);

        assertThatThrownBy(() -> new LocalKeyWrapper(new AesGcmCipher(), new CryptoProperties("v1", corta, KEK)))
                .isInstanceOf(IllegalStateException.class);
    }
}
