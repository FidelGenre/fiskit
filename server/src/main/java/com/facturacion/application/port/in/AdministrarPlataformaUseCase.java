package com.facturacion.application.port.in;

import com.facturacion.application.command.SesionAdmin;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Panel de admin de la plataforma: ver todas las empresas, suspenderlas o reactivarlas, y el registro
 * de lo que hizo cada admin.
 *
 * <p>Platform admin panel: see every company, suspend or reactivate them, and the audit log.
 */
public interface AdministrarPlataformaUseCase {

    /**
     * @throws CredencialesInvalidasException si el email o la contraseña no coinciden
     * @throws CuentaBloqueadaException tras demasiados intentos fallidos seguidos
     */
    SesionAdminIniciada iniciarSesion(String email, String contrasenia);

    /** Idempotente. */
    void cerrarSesion(String tokenSesion);

    /** @return vacío si la sesión no existe, venció, fue cerrada o el admin está deshabilitado */
    Optional<SesionAdmin> sesion(String tokenSesion);

    PerfilAdmin perfil(SesionAdmin sesion);

    ResumenPlataforma resumen();

    List<EmpresaAdmin> empresas(String busqueda);

    /**
     * Suspende la empresa: pierde al instante el acceso al dashboard y a la API. Queda registrado con
     * el motivo.
     *
     * @throws DatosInvalidosException si falta el motivo
     * @throws RecursoNoEncontradoException si la empresa no existe
     */
    EmpresaAdmin suspender(SesionAdmin sesion, UUID empresaId, String motivo);

    /** @throws RecursoNoEncontradoException si la empresa no existe */
    EmpresaAdmin reactivar(SesionAdmin sesion, UUID empresaId);

    List<AccionAdmin> actividad();

    /**
     * Crea el primer admin al desplegar, a partir de la configuración. Si ya existe uno con ese email,
     * no lo modifica.
     *
     * @return true si lo creó
     * @throws DatosInvalidosException si algún dato no es válido
     */
    boolean crearAdminInicial(String email, String nombre, String contrasenia);

    record PerfilAdmin(UUID id, String nombre, String email) {
    }

    /** @param token se entrega una única vez; en la base solo queda su hash */
    record SesionAdminIniciada(String token, Instant expira, PerfilAdmin perfil) {
    }

    /** @param facturasMes facturas live autorizadas en el mes en curso, de todas las empresas */
    record ResumenPlataforma(long empresas, long activas, long suspendidas, long facturasMes) {
    }

    enum EstadoEmpresa {
        ACTIVA("ACTIVE"),
        SUSPENDIDA("SUSPENDED"),
        CERRADA("CLOSED");

        private final String codigo;

        EstadoEmpresa(String codigo) {
            this.codigo = codigo;
        }

        /** Valor en la base y en la API. / Value in the database and the API. */
        public String codigo() {
            return codigo;
        }

        public static EstadoEmpresa desde(String codigo) {
            for (EstadoEmpresa estado : values()) {
                if (estado.codigo.equals(codigo)) {
                    return estado;
                }
            }
            throw new IllegalArgumentException("Estado de empresa desconocido: " + codigo);
        }
    }

    /**
     * @param facturasMes facturas live autorizadas en el mes en curso
     * @param facturasTotal facturas de cualquier ambiente y estado
     */
    record EmpresaAdmin(UUID id, String nombre, String emailContacto, EstadoEmpresa estado, Instant creada,
            String duenio, String emailDuenio, boolean emailVerificado, Instant ultimoIngreso,
            long apiKeysActivas, long facturasMes, long facturasTotal) {
    }

    record AccionAdmin(long id, String emailAdmin, String accion, UUID empresaId, String empresa, String detalle,
            Instant fecha) {
    }
}
