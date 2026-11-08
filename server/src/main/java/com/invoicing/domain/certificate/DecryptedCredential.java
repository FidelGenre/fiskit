package com.invoicing.domain.certificate;

import java.util.UUID;

/**
 * A tenant's decrypted credential, ready to work against the tax authority.
 *
 * @param cuit issuer CUIT, which the tax authority requires on every WSFE call
 * @param certificatePem X.509 certificate in PEM
 * @param privateKeyPem RSA private key in PEM, without passphrase
 * @param dek the row's data key, also used to encrypt the access ticket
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
        return "DecryptedCredential[id=" + id + ", tenantId=" + tenantId + ", environment=" + environment + "]";
    }
}
