package com.facturacion.domain.certificado;

import java.util.UUID;

/**
 * Credencial de un tenant ya descifrada, lista para operar contra la autoridad fiscal.
 *
 * @param cuit CUIT del emisor, que la autoridad fiscal exige en cada llamada a WSFE
 * @param certificadoPem certificado X.509 en PEM
 * @param clavePrivadaPem clave privada RSA en PEM, sin passphrase
 * @param dek clave de datos de la fila, también usada para cifrar el ticket de acceso
 */
public record CredencialDescifrada(
        UUID id,
        UUID tenantId,
        Ambiente ambiente,
        long cuit,
        byte[] certificadoPem,
        byte[] clavePrivadaPem,
        byte[] dek) {

    @Override
    public String toString() {
        return "CredencialDescifrada[id=" + id + ", tenantId=" + tenantId + ", ambiente=" + ambiente + "]";
    }
}
