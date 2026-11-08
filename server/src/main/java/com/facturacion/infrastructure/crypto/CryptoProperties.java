package com.facturacion.infrastructure.crypto;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Claves maestras. Nunca se guardan en la base de datos ni en el repositorio: llegan por variables
 * de entorno o, en producción, se reemplazan por un KMS.
 *
 * @param kekId identificador de la clave maestra vigente; se guarda junto a cada DEK para poder rotarla
 * @param kekBase64 clave maestra AES-256 en Base64
 * @param cuitHmacKeyBase64 clave HMAC-SHA256 del índice de CUIT, en Base64
 */
@Validated
@ConfigurationProperties("app.crypto")
public record CryptoProperties(@NotBlank String kekId, @NotBlank String kekBase64, @NotBlank String cuitHmacKeyBase64) {
}
