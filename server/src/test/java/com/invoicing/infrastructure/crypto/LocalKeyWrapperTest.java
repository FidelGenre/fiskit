package com.invoicing.infrastructure.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.invoicing.infrastructure.crypto.KeyWrapper.WrappedDek;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class LocalKeyWrapperTest {

    private static final String KEK = Base64.getEncoder().encodeToString(new byte[32]);

    private final LocalKeyWrapper wrapper =
            new LocalKeyWrapper(new AesGcmCipher(), new CryptoProperties("v1", KEK, KEK));

    @Test
    void wrapsAndUnwrapsTheDek() {
        byte[] dek = new byte[32];
        dek[0] = 7;

        WrappedDek wrapped = wrapper.wrap(dek);

        assertThat(wrapped.kekId()).isEqualTo("v1");
        assertThat(wrapped.value()).isNotEqualTo(dek);
        assertThat(wrapper.unwrap(wrapped.value(), "v1")).isEqualTo(dek);
    }

    @Test
    void failsWithAnUnconfiguredKek() {
        WrappedDek wrapped = wrapper.wrap(new byte[32]);

        assertThatThrownBy(() -> wrapper.unwrap(wrapped.value(), "v0"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("v0");
    }

    @Test
    void rejectsAKekThatIsNot256Bits() {
        String tooShort = Base64.getEncoder().encodeToString(new byte[16]);

        assertThatThrownBy(() -> new LocalKeyWrapper(new AesGcmCipher(), new CryptoProperties("v1", tooShort, KEK)))
                .isInstanceOf(IllegalStateException.class);
    }
}
