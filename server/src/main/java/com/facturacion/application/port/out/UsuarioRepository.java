package com.facturacion.application.port.out;

import com.facturacion.application.port.in.GestionarCuentaUseCase.Perfil;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Usuarios del dashboard. / Dashboard users. */
public interface UsuarioRepository {

    /**
     * Crea la empresa y su usuario dueño en una sola transacción.
     *
     * @param email ya normalizado (sin espacios y en minúsculas)
     * @throws EmailYaRegistradoException si el email ya existe
     */
    Perfil registrarEmpresa(String empresa, String nombre, String email, String hashContrasenia);

    Optional<UsuarioParaIngreso> buscarParaIngreso(String email);

    /**
     * Suma un intento fallido. Al llegar a {@code maximoFallos} bloquea la cuenta hasta
     * {@code bloquearHasta} y reinicia el contador. Es atómico: dos intentos simultáneos cuentan dos.
     */
    void registrarFallo(UUID usuarioId, int maximoFallos, Instant bloquearHasta);

    /** Reinicia los intentos fallidos y guarda la fecha del ingreso. */
    void registrarIngreso(UUID usuarioId);

    Optional<Perfil> perfil(UUID usuarioId);

    /** @param email ya normalizado. @return vacío si no existe o si el usuario o su empresa están inactivos */
    Optional<Perfil> perfilActivoPorEmail(String email);

    void marcarEmailVerificado(UUID usuarioId);

    /** Cambia la contraseña y quita el bloqueo por intentos fallidos. */
    void cambiarContrasenia(UUID usuarioId, String hashContrasenia);

    /** @param activo el usuario y su empresa están activos */
    record UsuarioParaIngreso(UUID id, String hashContrasenia, boolean activo, Instant bloqueadoHasta) {

        @Override
        public String toString() {
            return "UsuarioParaIngreso[id=" + id + ", activo=" + activo + "]";
        }
    }
}
