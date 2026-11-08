package com.facturacion.application.port.out;

import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.domain.certificado.CredencialDescifrada;
import java.util.UUID;

public interface CredencialPort {

    /** Credencial activa del tenant para el ambiente, con el material ya descifrado. */
    CredencialDescifrada obtenerActiva(UUID tenantId, Ambiente ambiente);
}
