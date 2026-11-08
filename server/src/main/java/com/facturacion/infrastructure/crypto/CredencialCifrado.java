package com.facturacion.infrastructure.crypto;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Cifra cada campo de credentials con la DEK de la fila. El contexto ata el dato a su fila y
 * columna: copiar un cifrado a otra credencial hace fallar el descifrado.
 */
@Component
public class CredencialCifrado {

    private final AesGcmCipher cipher;

    public CredencialCifrado(AesGcmCipher cipher) {
        this.cipher = cipher;
    }

    public byte[] cifrar(UUID credencialId, String columna, byte[] valor, byte[] dek) {
        return cipher.cifrar(valor, dek, contexto(credencialId, columna));
    }

    public byte[] descifrar(UUID credencialId, String columna, byte[] cifrado, byte[] dek) {
        return cipher.descifrar(cifrado, dek, contexto(credencialId, columna));
    }

    private static byte[] contexto(UUID credencialId, String columna) {
        return ("credentials|" + credencialId + "|" + columna).getBytes(StandardCharsets.UTF_8);
    }
}
