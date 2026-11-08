package com.facturacion.application.port.out;

import java.time.Instant;

public interface ValidadorCertificadoPort {

    /**
     * Comprueba que el certificado X.509 esté vigente y que la clave privada le corresponda.
     *
     * @throws com.facturacion.application.port.in.DatosInvalidosException con campo certificate o private_key
     */
    CertificadoInfo validar(byte[] certificadoPem, byte[] clavePrivadaPem);

    /**
     * @param cuit CUIT del campo SERIALNUMBER del sujeto, como en los certificados que emite la autoridad fiscal;
     *     null si el certificado no lo informa
     */
    record CertificadoInfo(Long cuit, Instant validoDesde, Instant validoHasta, byte[] sha256) {
    }
}
