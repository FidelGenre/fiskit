package com.invoicing.application.port.out;

/** Generates a new private key and the certificate signing request (CSR) the company uploads to the tax authority. */
public interface CertificateRequestGeneratorPort {

    /**
     * @param companyName goes in the subject's O field
     * @param alias system name, goes in the subject's CN field
     */
    GeneratedRequest generate(long cuit, String companyName, String alias);

    /** @param privateKeyPem PKCS#8 PEM, without passphrase; never leaves the server */
    record GeneratedRequest(byte[] csrPem, byte[] privateKeyPem) {

        @Override
        public String toString() {
            return "SolicitudGenerada[csr=" + csrPem.length + " bytes]";
        }
    }
}
