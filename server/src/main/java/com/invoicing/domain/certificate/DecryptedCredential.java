package com.invoicing.domain.certificate;

import java.util.UUID;

/**
 * A tenant's decrypted credential, ready to work against the tax authority.
 *
 * @param cuit issuer CUIT, which the tax authority requires on every WSFE call
 * @param certificatePem X.509 certificate in PEM; for a delegated credential, the platform's
 * @param privateKeyPem RSA private key in PEM, without passphrase; for a delegated credential, the platform's
 * @param dek the row's data key, also used to encrypt the access ticket
 * @param signer for a delegated credential, the platform's own credential: it signs the WSAA requests and
 *     holds the access ticket, shared by every company that delegated to it. Null for an own certificate
 */
public record DecryptedCredential(
        UUID id,
        UUID tenantId,
        Environment environment,
        long cuit,
        byte[] certificatePem,
        byte[] privateKeyPem,
        byte[] dek,
        DecryptedCredential signer) {

    /** A credential with its own certificate. */
    public DecryptedCredential(UUID id, UUID tenantId, Environment environment, long cuit, byte[] certificatePem,
            byte[] privateKeyPem, byte[] dek) {
        this(id, tenantId, environment, cuit, certificatePem, privateKeyPem, dek, null);
    }

    /** A credential by delegation: the company's CUIT, signed with the platform's certificate. */
    public static DecryptedCredential delegated(UUID id, UUID tenantId, long cuit, DecryptedCredential signer) {
        return new DecryptedCredential(id, tenantId, signer.environment(), cuit, signer.certificatePem(),
                signer.privateKeyPem(), signer.dek(), signer);
    }

    public boolean delegated() {
        return signer != null;
    }

    /** The credential whose certificate requests and stores the WSAA access ticket. */
    public DecryptedCredential ticketHolder() {
        return signer == null ? this : signer;
    }

    @Override
    public String toString() {
        return "DecryptedCredential[id=" + id + ", tenantId=" + tenantId + ", environment=" + environment
                + (signer == null ? "" : ", delegated") + "]";
    }
}
