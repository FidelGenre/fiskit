package com.invoicing.application.port.in;

import com.invoicing.application.command.TenantContext;
import java.util.Optional;

public interface AuthenticateApiKeyUseCase {

    /**
     * Resuelve el tenant y el ambiente de una API key. No distingue por qué una clave es inválida,
     * para no dar pistas a quien prueba claves.
     *
     * @return vacío si la clave no existe, está revocada o vencida, o su tenant no está activo
     */
    Optional<TenantContext> authenticate(String apiKey);
}
