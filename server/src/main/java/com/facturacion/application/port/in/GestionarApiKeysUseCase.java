package com.facturacion.application.port.in;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.domain.certificado.Ambiente;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface GestionarApiKeysUseCase {

    /**
     * Genera una API key. El secreto se devuelve solo en esta respuesta: se guarda únicamente su hash,
     * así que después no se puede volver a mostrar.
     */
    ApiKeyCreada crear(SesionPanel sesion, Ambiente ambiente, String nombre);

    List<ApiKeyResumen> listar(SesionPanel sesion);

    /** @throws RecursoNoEncontradoException si la clave no existe para el tenant */
    ApiKeyResumen revocar(SesionPanel sesion, UUID apiKeyId);

    /** @param prefijo los primeros caracteres de la clave, para reconocerla sin exponerla */
    record ApiKeyResumen(UUID id, String nombre, Ambiente ambiente, String prefijo, Instant creadaEn,
            Instant ultimoUso, Instant revocadaEn) {
    }

    record ApiKeyCreada(ApiKeyResumen resumen, String secreto) {

        @Override
        public String toString() {
            return "ApiKeyCreada[" + resumen + "]";
        }
    }
}
