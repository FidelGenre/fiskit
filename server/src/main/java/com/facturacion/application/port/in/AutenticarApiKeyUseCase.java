package com.facturacion.application.port.in;

import com.facturacion.application.command.ContextoTenant;
import java.util.Optional;

public interface AutenticarApiKeyUseCase {

    /**
     * Resuelve el tenant y el ambiente de una API key. No distingue por qué una clave es inválida,
     * para no dar pistas a quien prueba claves.
     *
     * @return vacío si la clave no existe, está revocada o vencida, o su tenant no está activo
     */
    Optional<ContextoTenant> autenticar(String apiKey);
}
