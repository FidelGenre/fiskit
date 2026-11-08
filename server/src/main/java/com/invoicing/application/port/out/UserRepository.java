package com.invoicing.application.port.out;

import com.invoicing.application.port.in.ManageAccountUseCase.Profile;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Usuarios del dashboard. / Dashboard users. */
public interface UserRepository {

    /**
     * Crea la empresa y su usuario dueño en una sola transacción.
     *
     * @param email ya normalizado (sin espacios y en minúsculas)
     * @throws EmailYaRegistradoException si el email ya existe
     */
    Profile registerCompany(String company, String name, String email, String passwordHash);

    Optional<LoginUser> findForLogin(String email);

    /**
     * Suma un intento fallido. Al llegar a {@code maximoFallos} bloquea la cuenta hasta
     * {@code bloquearHasta} y reinicia el contador. Es atómico: dos intentos simultáneos cuentan dos.
     */
    void registerFailure(UUID userId, int maxFailures, Instant lockUntil);

    /** Reinicia los intentos fallidos y guarda la fecha del ingreso. */
    void registerLogin(UUID userId);

    Optional<Profile> profile(UUID userId);

    /** @param email ya normalizado. @return vacío si no existe o si el usuario o su empresa están inactivos */
    Optional<Profile> activeProfileByEmail(String email);

    void markEmailVerified(UUID userId);

    /** Cambia la contraseña y quita el bloqueo por intentos fallidos. */
    void changePassword(UUID userId, String passwordHash);

    /** @param activo el usuario y su empresa están activos */
    record LoginUser(UUID id, String passwordHash, boolean active, Instant lockedUntil) {

        @Override
        public String toString() {
            return "UsuarioParaIngreso[id=" + id + ", activo=" + active + "]";
        }
    }
}
