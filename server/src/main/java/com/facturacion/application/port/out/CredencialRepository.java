package com.facturacion.application.port.out;

import com.facturacion.application.port.in.GestionarCredencialesUseCase.CredencialResumen;
import com.facturacion.application.port.out.ValidadorCertificadoPort.CertificadoInfo;
import com.facturacion.domain.certificado.Ambiente;
import java.util.List;
import java.util.UUID;

/** Escritura y listado de credentials. El adaptador cifra CUIT, certificado y clave. */
public interface CredencialRepository {

    /** Guarda la credencial como ACTIVE y deja REPLACED la anterior del mismo CUIT y ambiente. */
    CredencialResumen registrar(UUID tenantId, Ambiente ambiente, long cuit, byte[] certificadoPem,
            byte[] clavePrivadaPem, CertificadoInfo info);

    List<CredencialResumen> listar(UUID tenantId);
}
