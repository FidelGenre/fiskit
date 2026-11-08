package com.invoicing.application.port.out;

import java.time.Instant;

public interface CertificateValidatorPort {

    /**
     * Checks that the X.509 certificate is valid and that the private key matches it.
     *
     * @throws com.invoicing.application.port.in.InvalidDataException with field certificate or private_key
     */
    CertificateInfo validate(byte[] certificatePem, byte[] privateKeyPem);

    /**
     * @param cuit CUIT from the subject's SERIALNUMBER field, as in the certificates the tax authority issues;
     *     null if the certificate does not include it
     */
    record CertificateInfo(Long cuit, Instant validFrom, Instant validUntil, byte[] sha256) {
    }
}
