package com.invoicing.infrastructure.crypto;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Master keys. They are never stored in the database or the repository: they come from environment
 * variables or, in production, are replaced by a KMS.
 *
 * @param kekId identifier of the current master key; stored next to each DEK so it can be rotated
 * @param kekBase64 AES-256 master key in Base64
 * @param cuitHmacKeyBase64 HMAC-SHA256 key for the CUIT index, in Base64
 */
@Validated
@ConfigurationProperties("app.crypto")
public record CryptoProperties(@NotBlank String kekId, @NotBlank String kekBase64, @NotBlank String cuitHmacKeyBase64) {
}
