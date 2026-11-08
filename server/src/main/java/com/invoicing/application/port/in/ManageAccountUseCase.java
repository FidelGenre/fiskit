package com.invoicing.application.port.in;

import com.invoicing.application.command.DashboardSession;
import java.time.Instant;
import java.util.UUID;

/**
 * Alta de empresas, inicio y cierre de sesión del dashboard.
 *
 * <p>Company sign-up, dashboard login and logout.
 */
public interface ManageAccountUseCase {

    /**
     * Crea la empresa con su primer usuario (dueño) y abre una sesión.
     *
     * @throws DatosInvalidosException si algún dato no es válido
     * @throws com.facturacion.application.port.out.EmailYaRegistradoException si el email ya tiene cuenta
     */
    StartedSession register(RegisterAccountCommand command);

    /**
     * @throws CredencialesInvalidasException si el email o la contraseña no coinciden (no dice cuál)
     * @throws CuentaBloqueadaException tras demasiados intentos fallidos seguidos
     */
    StartedSession startSession(String email, String password);

    /** Idempotente: cerrar una sesión inexistente o ya cerrada no falla. */
    void closeSession(String sessionToken);

    Profile profile(DashboardSession session);

    /** @throws EmailNoVerificadoException si la persona todavía no verificó su email */
    void requireEmailVerified(DashboardSession session);

    record RegisterAccountCommand(String company, String name, String email, String password) {

        /** Nunca imprime la contraseña en logs. / Never prints the password. */
        @Override
        public String toString() {
            return "RegistrarCuentaCommand[empresa=" + company + ", email=" + email + "]";
        }
    }

    record Profile(UUID userId, String name, String email, UUID tenantId, String company,
            boolean emailVerified) {
    }

    /** @param token se entrega una única vez; en la base solo queda su hash */
    record StartedSession(String token, Instant expires, Profile profile) {
    }
}
