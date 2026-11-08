package com.invoicing.infrastructure.crypto;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Encrypts each credentials field with the row's DEK. The context binds the value to its row and
 * column: copying a ciphertext to another credential makes decryption fail.
 */
@Component
public class CredentialEncryption {

    private final AesGcmCipher cipher;

    public CredentialEncryption(AesGcmCipher cipher) {
        this.cipher = cipher;
    }

    public byte[] encrypt(UUID credentialId, String column, byte[] value, byte[] dek) {
        return cipher.encrypt(value, dek, context(credentialId, column));
    }

    public byte[] decrypt(UUID credentialId, String column, byte[] encrypted, byte[] dek) {
        return cipher.decrypt(encrypted, dek, context(credentialId, column));
    }

    private static byte[] context(UUID credentialId, String column) {
        return ("credentials|" + credentialId + "|" + column).getBytes(StandardCharsets.UTF_8);
    }
}
