package com.invoicing.application.port.in;

import com.invoicing.application.command.DashboardSession;

/**
 * Verificación del email y recuperación de la contraseña, con enlaces de un solo uso por email.
 *
 * <p>Email verification and password reset, with single-use links sent by email.
 */
public interface AccountRecoveryUseCase {

    /** @throws TokenInvalidoException si el enlace no existe, ya se usó o venció */
    void verifyEmail(String token);

    /** Manda otro enlace de verificación. Si el email ya está verificado no hace nada. */
    void resendVerification(DashboardSession session);

    /**
     * Manda un enlace para elegir otra contraseña. Si el email no tiene cuenta no hace nada y no
     * falla: la respuesta no revela qué emails están registrados.
     */
    void requestReset(String email);

    /**
     * Cambia la contraseña, cierra todas las sesiones abiertas y avisa por email.
     *
     * @throws DatosInvalidosException si la contraseña nueva no es válida (el enlace sigue sirviendo)
     * @throws TokenInvalidoException si el enlace no existe, ya se usó o venció
     */
    void resetPassword(String token, String newPassword);
}
