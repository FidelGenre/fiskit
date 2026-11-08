package com.invoicing.domain.certificate;

import java.util.UUID;

/**
 * Credencial de un tenant ya descifrada, lista para operar contra la autoridad fiscal.
 *
 * @param cuit CUIT del emisor, que la autoridad fiscal exige en cada llamada a WSFE
 * @param certificadoPem certificado X.509 en PEM
 * @param clavePrivadaPem clave privada RSA en PEM, sin passphrase
 * @param dek clave de datos de la fila, también usada para cifrar el ticket de acceso
 */
public record DecryptedCredential(
        UUID id,
        UUID tenantId,
        Environment environment,
        long cuit,
        byte[] certificatePem,
        byte[] privateKeyPem,
        byte[] dek) {

    @Override
    public String toString() {
        return "CredencialDescifrada[id=" + id + ", tenantId=" + tenantId + ", ambiente=" + environment + "]";
    }
}
