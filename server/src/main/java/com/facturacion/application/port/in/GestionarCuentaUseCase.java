package com.facturacion.application.port.in;

import com.facturacion.application.command.SesionPanel;
import java.time.Instant;
import java.util.UUID;

/**
 * Alta de empresas, inicio y cierre de sesión del dashboard.
 *
 * <p>Company sign-up, dashboard login and logout.
 */
public interface GestionarCuentaUseCase {

    /**
     * Crea la empresa con su primer usuario (dueño) y abre una sesión.
     *
     * @throws DatosInvalidosException si algún dato no es válido
     * @throws com.facturacion.application.port.out.EmailYaRegistradoException si el email ya tiene cuenta
     */
    SesionIniciada registrar(RegistrarCuentaCommand command);

    /**
     * @throws CredencialesInvalidasException si el email o la contraseña no coinciden (no dice cuál)
     * @throws CuentaBloqueadaException tras demasiados intentos fallidos seguidos
     */
    SesionIniciada iniciarSesion(String email, String contrasenia);

    /** Idempotente: cerrar una sesión inexistente o ya cerrada no falla. */
    void cerrarSesion(String tokenSesion);

    Perfil perfil(SesionPanel sesion);

    /** @throws EmailNoVerificadoException si la persona todavía no verificó su email */
    void exigirEmailVerificado(SesionPanel sesion);

    record RegistrarCuentaCommand(String empresa, String nombre, String email, String contrasenia) {

        /** Nunca imprime la contraseña en logs. / Never prints the password. */
        @Override
        public String toString() {
            return "RegistrarCuentaCommand[empresa=" + empresa + ", email=" + email + "]";
        }
    }

    record Perfil(UUID usuarioId, String nombre, String email, UUID tenantId, String empresa,
            boolean emailVerificado) {
    }

    /** @param token se entrega una única vez; en la base solo queda su hash */
    record SesionIniciada(String token, Instant expira, Perfil perfil) {
    }
}
