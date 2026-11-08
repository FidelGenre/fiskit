package com.invoicing.application.port.out;

import com.invoicing.application.port.in.PlatformAdminUseCase.AdminAction;
import com.invoicing.application.port.in.PlatformAdminUseCase.AdminCompany;
import com.invoicing.application.port.in.PlatformAdminUseCase.CompanyStatus;
import com.invoicing.application.port.in.PlatformAdminUseCase.PlatformSummary;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Datos de todas las empresas, para el panel de admin. Es lo único que lee entre empresas: lo hace
 * con un permiso de solo lectura que la base habilita por transacción.
 *
 * <p>Cross-company data for the admin panel, read with a read-only permission enabled per transaction.
 */
public interface PlatformRepository {

    /** @param desde inicio del mes en curso, para contar las facturas del mes */
    PlatformSummary summary(Instant from);

    /** @param busqueda texto a buscar en el nombre o el email; vacío trae todas */
    List<AdminCompany> companies(String search, Instant from, int limit);

    Optional<AdminCompany> company(UUID companyId, Instant from);

    /** Cambia el estado solo si hoy es {@code actual}. @return true si lo cambió */
    boolean changeStatus(UUID companyId, CompanyStatus current, CompanyStatus next);

    void registerAction(UUID adminId, String action, UUID companyId, String detail);

    List<AdminAction> actions(int limit);
}
