package com.facturacion.application.port.out;

/** Genera una clave privada nueva y el pedido de certificado (CSR) que la empresa sube a la autoridad fiscal. */
public interface GeneradorSolicitudCertificadoPort {

    /**
     * @param razonSocial va en el campo O del sujeto
     * @param alias nombre del sistema, va en el campo CN del sujeto
     */
    SolicitudGenerada generar(long cuit, String razonSocial, String alias);

    /** @param clavePrivadaPem PKCS#8 en PEM, sin passphrase; nunca sale del servidor */
    record SolicitudGenerada(byte[] csrPem, byte[] clavePrivadaPem) {

        @Override
        public String toString() {
            return "SolicitudGenerada[csr=" + csrPem.length + " bytes]";
        }
    }
}
