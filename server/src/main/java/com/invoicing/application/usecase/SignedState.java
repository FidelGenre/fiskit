package com.invoicing.application.usecase;

import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.message.Message;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * The OAuth state of an app installation: the company and environment, signed with a server key and
 * valid for a few minutes, so a redirect cannot connect someone else's account to a company.
 */
final class SignedState {

    private static final Duration LIFETIME = Duration.ofMinutes(15);

    private final byte[] key;
    private final Clock clock;

    SignedState(byte[] key, Clock clock) {
        this.key = key.clone();
        this.clock = clock;
    }

    String create(UUID tenantId, Environment environment) {
        String payload = tenantId + ":" + environment.name() + ":" + clock.instant().plus(LIFETIME).getEpochSecond();
        String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return encoded + "." + sign(encoded);
    }

    /**
     * @return the environment chosen when the installation started
     * @throws InvalidDataException if the state was not signed here, expired or belongs to another company
     */
    Environment verify(UUID tenantId, String state) {
        InvalidDataException invalid = new InvalidDataException("state", Message.of("store.stateInvalid"));
        if (state == null || !state.contains(".")) {
            throw invalid;
        }
        String encoded = state.substring(0, state.indexOf('.'));
        String signature = state.substring(state.indexOf('.') + 1);
        if (!MessageDigest.isEqual(sign(encoded).getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8))) {
            throw invalid;
        }
        try {
            String[] parts = new String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8).split(":");
            if (parts.length != 3 || !parts[0].equals(tenantId.toString())
                    || Instant.ofEpochSecond(Long.parseLong(parts[2])).isBefore(clock.instant())) {
                throw invalid;
            }
            return Environment.valueOf(parts[1]);
        } catch (IllegalArgumentException e) {
            throw invalid;
        }
    }

    private String sign(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
