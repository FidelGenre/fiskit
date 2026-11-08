package com.facturacion.application.port.out;

import com.facturacion.application.port.in.GestionarApiKeysUseCase.ApiKeyResumen;
import com.facturacion.domain.certificado.Ambiente;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApiKeyRepository {

    /** Busca por el SHA-256 de la clave completa; la clave nunca se guarda. */
    Optional<ApiKeyRegistrada> buscarPorHash(byte[] hash);

    /** Actualiza last_used_at. Puede omitir escrituras muy seguidas para no cargar la base. */
    void registrarUso(UUID apiKeyId);

    ApiKeyResumen guardar(UUID tenantId, Ambiente ambiente, String nombre, String prefijo, byte[] hash);

    List<ApiKeyResumen> listar(UUID tenantId);

    /** @return vacío si la clave no existe para el tenant */
    Optional<ApiKeyResumen> revocar(UUID tenantId, UUID apiKeyId);

    /**
     * @param expiraEn null si no vence
     * @param revocadaEn null si está vigente
     */
    record ApiKeyRegistrada(
            UUID id, UUID tenantId, Ambiente ambiente, Instant expiraEn, Instant revocadaEn, boolean tenantActivo) {
    }
}
