package com.facturacion.application.port.in;

import com.facturacion.application.command.SesionPanel;
import java.util.Optional;

/**
 * Autentica las llamadas del servidor del dashboard (patrón backend-for-frontend) en dos niveles: el
 * token interno prueba que llama nuestro servidor, y el token de sesión identifica a la persona.
 *
 * <p>Authenticates calls from the dashboard server on two levels: the internal token proves the
 * caller is our server, and the session token identifies the person.
 */
public interface AutenticarPanelUseCase {

    /** Compara en tiempo constante con el token configurado. */
    boolean tokenInternoValido(String tokenInterno);

    /** @return vacío si la sesión no existe, venció, fue cerrada, o el usuario o la empresa están inactivos */
    Optional<SesionPanel> sesion(String tokenSesion);
}
