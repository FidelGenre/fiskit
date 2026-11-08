package com.invoicing.infrastructure.crypto;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Local master key, taken from configuration. Fine for development and an MVP; in production use a
 * {@link KeyWrapper} backed by a KMS, where the KEK never leaves the service.
 */
@Component
@EnableConfigurationProperties(CryptoProperties.class)
public class LocalKeyWrapper implements KeyWrapper {

    private final AesGcmCipher cipher;
    private final String kekId;
    private final byte[] kek;

    public LocalKeyWrapper(AesGcmCipher cipher, CryptoProperties properties) {
        this.cipher = cipher;
        this.kekId = properties.kekId();
        this.kek = Base64.getDecoder().decode(properties.kekBase64());
        if (kek.length != 32) {
            throw new IllegalStateException("app.crypto.kek-base64 must be a 256-bit key");
        }
    }

    @Override
    public WrappedDek wrap(byte[] dek) {
        return new WrappedDek(cipher.encrypt(dek, kek, context(kekId)), kekId);
    }

    @Override
    public byte[] unwrap(byte[] wrappedDek, String storedKekId) {
        if (!kekId.equals(storedKekId)) {
            throw new IllegalStateException("The DEK was wrapped with KEK '" + storedKekId
                    + "', which is not configured");
        }
        return cipher.decrypt(wrappedDek, kek, context(storedKekId));
    }

    private static byte[] context(String kekId) {
        return ("dek|" + kekId).getBytes(StandardCharsets.UTF_8);
    }
}
