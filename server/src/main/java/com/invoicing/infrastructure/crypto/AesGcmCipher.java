package com.invoicing.infrastructure.crypto;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * AES-256-GCM with the database format: nonce (12 bytes) || ciphertext || tag (16 bytes).
 * The associated data binds the ciphertext to its context: copying it to another row makes decryption fail.
 */
@Component
public class AesGcmCipher {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int KEY_BYTES = 32;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecureRandom random = new SecureRandom();

    public byte[] encrypt(byte[] plaintext, byte[] key, byte[] associatedData) {
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            Cipher cipher = start(Cipher.ENCRYPT_MODE, key, nonce, associatedData);
            byte[] encrypted = cipher.doFinal(plaintext);
            return ByteBuffer.allocate(NONCE_BYTES + encrypted.length).put(nonce).put(encrypted).array();
        } catch (GeneralSecurityException e) {
            throw new EncryptionException("Could not encrypt the value", e);
        }
    }

    public byte[] decrypt(byte[] message, byte[] key, byte[] associatedData) {
        if (message.length < NONCE_BYTES + TAG_BITS / 8) {
            throw new EncryptionException("The ciphertext is truncated", null);
        }
        try {
            byte[] nonce = Arrays.copyOf(message, NONCE_BYTES);
            Cipher cipher = start(Cipher.DECRYPT_MODE, key, nonce, associatedData);
            return cipher.doFinal(message, NONCE_BYTES, message.length - NONCE_BYTES);
        } catch (GeneralSecurityException e) {
            throw new EncryptionException("Could not decrypt the value: wrong key or context", e);
        }
    }

    private Cipher start(int mode, byte[] key, byte[] nonce, byte[] associatedData)
            throws GeneralSecurityException {
        if (key == null || key.length != KEY_BYTES) {
            throw new EncryptionException("La clave debe tener 256 bits", null);
        }
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD(associatedData);
        return cipher;
    }

    public static class EncryptionException extends RuntimeException {
        public EncryptionException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
