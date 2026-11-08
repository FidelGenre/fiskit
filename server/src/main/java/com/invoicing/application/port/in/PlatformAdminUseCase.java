package com.invoicing.application.port.in;

import com.invoicing.application.command.AdminSession;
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
public interface PlatformAdminUseCase {

    /**
     * @throws CredencialesInvalidasException si el email o la contraseña no coinciden
     * @throws CuentaBloqueadaException tras demasiados intentos fallidos seguidos
     */
    StartedAdminSession startSession(String email, String password);

    /** Idempotente. */
    void closeSession(String sessionToken);

    /** @return vacío si la sesión no existe, venció, fue cerrada o el admin está deshabilitado */
    Optional<AdminSession> session(String sessionToken);

    AdminProfile profile(AdminSession session);

    PlatformSummary summary();

    List<AdminCompany> companies(String search);

    /**
     * Suspende la empresa: pierde al instante el acceso al dashboard y a la API. Queda registrado con
     * el motivo.
     *
     * @throws DatosInvalidosException si falta el motivo
     * @throws RecursoNoEncontradoException si la empresa no existe
     */
    AdminCompany suspend(AdminSession session, UUID companyId, String reason);

    /** @throws RecursoNoEncontradoException si la empresa no existe */
    AdminCompany reactivate(AdminSession session, UUID companyId);

    List<AdminAction> activity();

    /**
     * Crea el primer admin al desplegar, a partir de la configuración. Si ya existe uno con ese email,
     * no lo modifica.
     *
     * @return true si lo creó
     * @throws DatosInvalidosException si algún dato no es válido
     */
    boolean createInitialAdmin(String email, String name, String password);

    record AdminProfile(UUID id, String name, String email) {
    }

    /** @param token se entrega una única vez; en la base solo queda su hash */
    record StartedAdminSession(String token, Instant expires, AdminProfile profile) {
    }

    /** @param facturasMes facturas live autorizadas en el mes en curso, de todas las empresas */
    record PlatformSummary(long companies, long active, long suspended, long monthlyInvoices) {
    }

    enum CompanyStatus {
        ACTIVE("ACTIVE"),
        SUSPENDED("SUSPENDED"),
        CLOSED("CLOSED");

        private final String code;

        CompanyStatus(String code) {
            this.code = code;
        }

        /** Valor en la base y en la API. / Value in the database and the API. */
        public String code() {
            return code;
        }

        public static CompanyStatus from(String code) {
            for (CompanyStatus status : values()) {
                if (status.code.equals(code)) {
                    return status;
                }
            }
            throw new IllegalArgumentException("Estado de empresa desconocido: " + code);
        }
    }

    /**
     * @param facturasMes facturas live autorizadas en el mes en curso
     * @param facturasTotal facturas de cualquier ambiente y estado
     */
    record AdminCompany(UUID id, String name, String emailContact, CompanyStatus status, Instant created,
            String owner, String emailOwner, boolean emailVerified, Instant lastLoginAt,
            long activeApiKeys, long monthlyInvoices, long totalInvoices) {
    }

    record AdminAction(long id, String adminEmail, String action, UUID companyId, String company, String detail,
            Instant date) {
    }
}
