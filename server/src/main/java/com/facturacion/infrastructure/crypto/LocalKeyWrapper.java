package com.facturacion.infrastructure.crypto;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Clave maestra local, tomada de la configuración. Sirve para desarrollo y para un MVP; en producción
 * conviene una implementación de {@link KeyWrapper} respaldada por un KMS, donde la KEK nunca sale
 * del servicio.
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
            throw new IllegalStateException("app.crypto.kek-base64 debe ser una clave de 256 bits");
        }
    }

    @Override
    public DekEnvuelta envolver(byte[] dek) {
        return new DekEnvuelta(cipher.cifrar(dek, kek, contexto(kekId)), kekId);
    }

    @Override
    public byte[] desenvolver(byte[] dekEnvuelta, String kekIdGuardado) {
        if (!kekId.equals(kekIdGuardado)) {
            throw new IllegalStateException("La DEK fue envuelta con la KEK '" + kekIdGuardado
                    + "', que no está configurada");
        }
        return cipher.descifrar(dekEnvuelta, kek, contexto(kekIdGuardado));
    }

    private static byte[] contexto(String kekId) {
        return ("dek|" + kekId).getBytes(StandardCharsets.UTF_8);
    }
}
