package com.facturacion.application.port.in;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.domain.certificado.Ambiente;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface GestionarCredencialesUseCase {

    /**
     * Valida el par certificado y clave, comprueba que el certificado sea del CUIT indicado y lo guarda
     * cifrado. Si ya había uno activo para ese CUIT y ambiente, queda reemplazado.
     *
     * @throws DatosInvalidosException si el CUIT, el certificado o la clave no son válidos
     */
    CredencialResumen registrar(SesionPanel sesion, RegistrarCredencialCommand comando);

    List<CredencialResumen> listar(SesionPanel sesion);

    /** @param cuit tal como lo escribió el usuario; se aceptan guiones */
    record RegistrarCredencialCommand(Ambiente ambiente, String cuit, byte[] certificadoPem, byte[] clavePrivadaPem) {

        @Override
        public String toString() {
            return "RegistrarCredencialCommand[ambiente=" + ambiente + ", cuit=" + cuit + "]";
        }
    }

    /** @param estado ACTIVE, REPLACED o REVOKED */
    record CredencialResumen(
            UUID id, Ambiente ambiente, long cuit, Instant validoDesde, Instant validoHasta, String estado, Instant creadaEn) {
    }
}
