package com.facturacion.infrastructure.crypto;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Índice ciego del CUIT: permite buscar y exigir unicidad sin guardarlo en claro. Usa HMAC con clave
 * secreta porque hay pocos CUIT posibles y un hash simple se recorrería por fuerza bruta.
 */
@Component
public class CuitHasher {

    private final SecretKeySpec clave;

    public CuitHasher(CryptoProperties properties) {
        byte[] bytes = Base64.getDecoder().decode(properties.cuitHmacKeyBase64());
        if (bytes.length < 32) {
            throw new IllegalStateException("app.crypto.cuit-hmac-key-base64 debe tener al menos 256 bits");
        }
        this.clave = new SecretKeySpec(bytes, "HmacSHA256");
    }

    public byte[] hash(long cuit) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(clave);
            return mac.doFinal(Long.toString(cuit).getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
