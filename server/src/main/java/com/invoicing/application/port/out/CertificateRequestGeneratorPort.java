package com.invoicing.application.port.out;

/** Genera una clave privada nueva y el pedido de certificado (CSR) que la empresa sube a la autoridad fiscal. */
public interface CertificateRequestGeneratorPort {

    /**
     * @param razonSocial va en el campo O del sujeto
     * @param alias nombre del sistema, va en el campo CN del sujeto
     */
    GeneratedRequest generate(long cuit, String companyName, String alias);

    /** @param clavePrivadaPem PKCS#8 en PEM, sin passphrase; nunca sale del servidor */
    record GeneratedRequest(byte[] csrPem, byte[] privateKeyPem) {

        @Override
        public String toString() {
            return "SolicitudGenerada[csr=" + csrPem.length + " bytes]";
        }
    }
}
