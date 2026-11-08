package com.invoicing.application.port.out;

import java.time.Instant;

public interface CertificateValidatorPort {

    /**
     * Comprueba que el certificado X.509 esté vigente y que la clave privada le corresponda.
     *
     * @throws com.facturacion.application.port.in.DatosInvalidosException con campo certificate o private_key
     */
    CertificateInfo validate(byte[] certificatePem, byte[] privateKeyPem);

    /**
     * @param cuit CUIT del campo SERIALNUMBER del sujeto, como en los certificados que emite la autoridad fiscal;
     *     null si el certificado no lo informa
     */
    record CertificateInfo(Long cuit, Instant validFrom, Instant validUntil, byte[] sha256) {
    }
}
