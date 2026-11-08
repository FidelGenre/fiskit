package com.invoicing.infrastructure.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.invoicing.infrastructure.crypto.AesGcmCipher.EncryptionException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class AesGcmCipherTest {

    private static final byte[] KEY = new byte[32];
    private static final byte[] CONTEXT = "fila-1".getBytes(StandardCharsets.UTF_8);
    private static final byte[] TEXT = "secret".getBytes(StandardCharsets.UTF_8);

    private final AesGcmCipher cipher = new AesGcmCipher();

    @Test
    void encryptsWithTheDocumentedFormatAndDecrypts() {
        byte[] encrypted = cipher.encrypt(TEXT, KEY, CONTEXT);

        assertThat(encrypted).hasSize(12 + TEXT.length + 16);
        assertThat(cipher.decrypt(encrypted, KEY, CONTEXT)).isEqualTo(TEXT);
    }

    @Test
    void usesADifferentNonceForEachEncryption() {
        assertThat(cipher.encrypt(TEXT, KEY, CONTEXT)).isNotEqualTo(cipher.encrypt(TEXT, KEY, CONTEXT));
    }

    @Test
    void failsIfTheDataIsCopiedToAnotherContext() {
        byte[] encrypted = cipher.encrypt(TEXT, KEY, CONTEXT);

        assertThatThrownBy(() -> cipher.decrypt(encrypted, KEY, "fila-2".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(EncryptionException.class);
    }

    @Test
    void failsIfTheDataWasTampered() {
        byte[] encrypted = cipher.encrypt(TEXT, KEY, CONTEXT);
        encrypted[encrypted.length - 1] ^= 1;

        assertThatThrownBy(() -> cipher.decrypt(encrypted, KEY, CONTEXT)).isInstanceOf(EncryptionException.class);
    }

    @Test
    void rejectsKeysThatAreNot256Bits() {
        assertThatThrownBy(() -> cipher.encrypt(TEXT, new byte[16], CONTEXT)).isInstanceOf(EncryptionException.class);
    }
}
