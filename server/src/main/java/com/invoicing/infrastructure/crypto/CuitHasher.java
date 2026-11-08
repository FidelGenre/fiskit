package com.invoicing.infrastructure.crypto;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Blind index for the CUIT: allows lookups and uniqueness without storing it in plaintext. Uses a
 * keyed HMAC because there are few possible CUITs and a plain hash could be brute-forced.
 */
@Component
public class CuitHasher {

    private final SecretKeySpec key;

    public CuitHasher(CryptoProperties properties) {
        byte[] bytes = Base64.getDecoder().decode(properties.cuitHmacKeyBase64());
        if (bytes.length < 32) {
            throw new IllegalStateException("app.crypto.cuit-hmac-key-base64 debe tener al menos 256 bits");
        }
        this.key = new SecretKeySpec(bytes, "HmacSHA256");
    }

    public byte[] hash(long cuit) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return mac.doFinal(Long.toString(cuit).getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
