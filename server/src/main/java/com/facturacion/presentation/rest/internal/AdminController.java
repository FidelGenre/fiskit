package com.facturacion.presentation.rest.internal;

import com.facturacion.application.command.SesionAdmin;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase.AccionAdmin;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase.EmpresaAdmin;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase.PerfilAdmin;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase.ResumenPlataforma;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase.SesionAdminIniciada;
import com.facturacion.application.port.in.LimitarUsoUseCase;
import com.facturacion.presentation.security.InternalTokenFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * Panel de admin de la plataforma. /internal/admin/auth/** solo exige el token interno; el resto,
 * una sesión de admin (header X-Admin-Session-Token).
 *
 * <p>Platform admin panel. /internal/admin/auth/** only needs the internal token; the rest needs an
 * admin session.
 */
@RestController
@RequestMapping(path = "/internal/admin", produces = MediaType.APPLICATION_JSON_VALUE)
public class AdminController {

    private final AdministrarPlataformaUseCase plataforma;
    private final LimitarUsoUseCase limitar;

    public AdminController(AdministrarPlataformaUseCase plataforma, LimitarUsoUseCase limitar) {
        this.plataforma = plataforma;
        this.limitar = limitar;
    }

    @PostMapping(path = "/auth/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    public AdminSessionResponse iniciarSesion(@RequestBody AccountController.LoginRequest pedido,
            HttpServletRequest request) {
        limitar.login(AccountController.ipCliente(request)).exigir();
        return AdminSessionResponse.desde(plataforma.iniciarSesion(pedido.email(), pedido.password()));
    }

    @PostMapping("/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cerrarSesion(
            @RequestHeader(name = InternalTokenFilter.HEADER_SESION_ADMIN, required = false) String token) {
        plataforma.cerrarSesion(token);
    }

    @GetMapping("/me")
    public AdminResponse yo(@AuthenticationPrincipal SesionAdmin sesion) {
        return AdminResponse.desde(plataforma.perfil(sesion));
    }

    @GetMapping("/overview")
    public OverviewResponse resumen() {
        ResumenPlataforma r = plataforma.resumen();
        return new OverviewResponse(r.empresas(), r.activas(), r.suspendidas(), r.facturasMes());
    }

    @GetMapping("/companies")
    public List<CompanyResponse> empresas(@RequestParam(name = "q", required = false) String busqueda) {
        return plataforma.empresas(busqueda).stream().map(CompanyResponse::desde).toList();
    }

    @PostMapping(path = "/companies/{id}/suspend", consumes = MediaType.APPLICATION_JSON_VALUE)
    public CompanyResponse suspender(@AuthenticationPrincipal SesionAdmin sesion, @PathVariable UUID id,
            @RequestBody SuspendRequest pedido) {
        return CompanyResponse.desde(plataforma.suspender(sesion, id, pedido.reason()));
    }

    @PostMapping("/companies/{id}/reactivate")
    public CompanyResponse reactivar(@AuthenticationPrincipal SesionAdmin sesion, @PathVariable UUID id) {
        return CompanyResponse.desde(plataforma.reactivar(sesion, id));
    }

    @GetMapping("/activity")
    public List<ActivityResponse> actividad() {
        return plataforma.actividad().stream().map(ActivityResponse::desde).toList();
    }

    record SuspendRequest(String reason) {
    }

    record AdminResponse(String id, String name, String email) {

        static AdminResponse desde(PerfilAdmin p) {
            return new AdminResponse(p.id().toString(), p.nombre(), p.email());
        }
    }

    /** @param sessionToken se entrega una única vez (returned only once) */
    @JsonNaming(SnakeCaseStrategy.class)
    record AdminSessionResponse(String sessionToken, Instant expiresAt, AdminResponse admin) {

        static AdminSessionResponse desde(SesionAdminIniciada s) {
            return new AdminSessionResponse(s.token(), s.expira(), AdminResponse.desde(s.perfil()));
        }
    }

    /** @param invoicesThisMonth facturas live autorizadas en el mes, de todas las empresas */
    @JsonNaming(SnakeCaseStrategy.class)
    record OverviewResponse(long companies, long active, long suspended, long invoicesThisMonth) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record CompanyResponse(String id, String name, String contactEmail, String status, Instant createdAt,
            String ownerName, String ownerEmail, boolean emailVerified, Instant lastLoginAt, long activeApiKeys,
            long invoicesThisMonth, long invoicesTotal) {

        static CompanyResponse desde(EmpresaAdmin e) {
            return new CompanyResponse(e.id().toString(), e.nombre(), e.emailContacto(),
                    e.estado().codigo().toLowerCase(java.util.Locale.ROOT), e.creada(), e.duenio(), e.emailDuenio(),
                    e.emailVerificado(), e.ultimoIngreso(), e.apiKeysActivas(), e.facturasMes(), e.facturasTotal());
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record ActivityResponse(long id, String adminEmail, String action, String companyId, String companyName,
            String details, Instant createdAt) {

        static ActivityResponse desde(AccionAdmin a) {
            return new ActivityResponse(a.id(), a.emailAdmin(), a.accion().toLowerCase(java.util.Locale.ROOT),
                    a.empresaId() == null ? null : a.empresaId().toString(), a.empresa(), a.detalle(), a.fecha());
        }
    }
}
