package com.invoicing.infrastructure.crypto;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Cifra cada campo de credentials con la DEK de la fila. El contexto ata el dato a su fila y
 * columna: copiar un cifrado a otra credencial hace fallar el descifrado.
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
