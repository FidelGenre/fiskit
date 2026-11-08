package com.facturacion.infrastructure.crypto;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * AES-256-GCM con el formato de la base de datos: nonce (12 bytes) || cifrado || tag (16 bytes).
 * Los datos asociados atan el cifrado a su contexto: copiarlo a otra fila hace fallar el descifrado.
 */
@Component
public class AesGcmCipher {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int KEY_BYTES = 32;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecureRandom random = new SecureRandom();

    public byte[] cifrar(byte[] textoPlano, byte[] clave, byte[] datosAsociados) {
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            Cipher cipher = iniciar(Cipher.ENCRYPT_MODE, clave, nonce, datosAsociados);
            byte[] cifrado = cipher.doFinal(textoPlano);
            return ByteBuffer.allocate(NONCE_BYTES + cifrado.length).put(nonce).put(cifrado).array();
        } catch (GeneralSecurityException e) {
            throw new CifradoException("No se pudo cifrar el dato", e);
        }
    }

    public byte[] descifrar(byte[] mensaje, byte[] clave, byte[] datosAsociados) {
        if (mensaje.length < NONCE_BYTES + TAG_BITS / 8) {
            throw new CifradoException("El dato cifrado está truncado", null);
        }
        try {
            byte[] nonce = Arrays.copyOf(mensaje, NONCE_BYTES);
            Cipher cipher = iniciar(Cipher.DECRYPT_MODE, clave, nonce, datosAsociados);
            return cipher.doFinal(mensaje, NONCE_BYTES, mensaje.length - NONCE_BYTES);
        } catch (GeneralSecurityException e) {
            throw new CifradoException("No se pudo descifrar el dato: clave o contexto incorrectos", e);
        }
    }

    private Cipher iniciar(int modo, byte[] clave, byte[] nonce, byte[] datosAsociados)
            throws GeneralSecurityException {
        if (clave == null || clave.length != KEY_BYTES) {
            throw new CifradoException("La clave debe tener 256 bits", null);
        }
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(modo, new SecretKeySpec(clave, "AES"), new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD(datosAsociados);
        return cipher;
    }

    public static class CifradoException extends RuntimeException {
        public CifradoException(String mensaje, Throwable causa) {
            super(mensaje, causa);
        }
    }
}
