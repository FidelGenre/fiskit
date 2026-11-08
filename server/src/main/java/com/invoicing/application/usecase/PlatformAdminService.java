package com.invoicing.application.usecase;

import com.invoicing.application.command.AdminSession;
import com.invoicing.application.port.in.PlatformAdminUseCase;
import com.invoicing.application.port.in.InvalidCredentialsException;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.ResourceNotFoundException;
import com.invoicing.application.port.out.AdminRepository;
import com.invoicing.application.port.out.PasswordHasherPort;
import com.invoicing.application.port.out.PlatformRepository;
import com.invoicing.application.port.out.UserRepository.LoginUser;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Panel de admin de la plataforma. Los admins no se registran: el primero se crea desde la
 * configuración del despliegue. Cada acción que cambia algo queda en el registro de auditoría.
 *
 * <p>Platform admin panel. Admins cannot sign up: the first one is created from deployment
 * configuration. Every change is written to the audit log.
 */
public class PlatformAdminService implements PlatformAdminUseCase {

    /** Más larga que la de las empresas: la cuenta de admin es la más sensible del sistema. */
    static final int MIN_PASSWORD = 12;
    static final int MAX_COMPANIES = 200;
    static final int MAX_ACTIONS = 100;
    private static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");
    private static final String TOKEN_PREFIX = "adm_";
    private static final int MAX_TOKEN_LENGTH = 128;

    static final String ACTION_LOGIN = "LOGIN";
    static final String ACTION_SUSPEND = "SUSPEND_COMPANY";
    static final String ACTION_REACTIVATE = "REACTIVATE_COMPANY";

    private final AdminRepository admins;
    private final PlatformRepository platform;
    private final PasswordHasherPort hash;
    private final Clock clock;
    private final Duration sessionDuration;
    private final LoginGuard control;

    public PlatformAdminService(AdminRepository admins, PlatformRepository platform,
            PasswordHasherPort hash, Clock clock, Duration sessionDuration) {
        this.admins = admins;
        this.platform = platform;
        this.hash = hash;
        this.clock = clock;
        this.sessionDuration = sessionDuration;
        this.control = new LoginGuard(hash, clock);
    }

    @Override
    public StartedAdminSession startSession(String email, String password) {
        String normalized = ManageAccountService.normalize(email);
        boolean tooLong = password != null && password.length() > ManageAccountService.MAX_PASSWORD;
        Optional<LoginUser> found = normalized.isEmpty() || tooLong
                ? Optional.empty()
                : admins.findForLogin(normalized);
        UUID adminId = control.verify(found, tooLong ? "" : password, admins::registerFailure);

        admins.registerLogin(adminId);
        AdminProfile profile = admins.profile(adminId).orElseThrow(InvalidCredentialsException::new);
        String token = RandomTokens.next(TOKEN_PREFIX);
        Instant expires = clock.instant().plus(sessionDuration);
        admins.createSession(adminId, AuthenticateApiKeyService.sha256(token), expires);
        platform.registerAction(adminId, ACTION_LOGIN, null, null);
        return new StartedAdminSession(token, expires, profile);
    }

    @Override
    public void closeSession(String sessionToken) {
        if (sessionToken != null && !sessionToken.isEmpty()) {
            admins.revokeSession(AuthenticateApiKeyService.sha256(sessionToken));
        }
    }

    @Override
    public Optional<AdminSession> session(String sessionToken) {
        if (sessionToken == null || sessionToken.isEmpty() || sessionToken.length() > MAX_TOKEN_LENGTH) {
            return Optional.empty();
        }
        return admins.findValidSession(AuthenticateApiKeyService.sha256(sessionToken), clock.instant());
    }

    @Override
    public AdminProfile profile(AdminSession session) {
        return admins.profile(session.adminId())
                .orElseThrow(() -> new ResourceNotFoundException("No existe el admin de la sesión"));
    }

    @Override
    public PlatformSummary summary() {
        return platform.summary(monthStart());
    }

    @Override
    public List<AdminCompany> companies(String search) {
        String text = search == null ? "" : search.strip();
        return platform.companies(text.length() > 100 ? text.substring(0, 100) : text, monthStart(),
                MAX_COMPANIES);
    }

    @Override
    public AdminCompany suspend(AdminSession session, UUID companyId, String reason) {
        String detail = ManageAccountService.text(reason, "reason", "el motivo de la suspensión", 3, 500);
        return changeStatus(session, companyId, CompanyStatus.ACTIVE, CompanyStatus.SUSPENDED, ACTION_SUSPEND,
                detail);
    }

    @Override
    public AdminCompany reactivate(AdminSession session, UUID companyId) {
        return changeStatus(session, companyId, CompanyStatus.SUSPENDED, CompanyStatus.ACTIVE, ACTION_REACTIVATE,
                null);
    }

    @Override
    public List<AdminAction> activity() {
        return platform.actions(MAX_ACTIONS);
    }

    @Override
    public boolean createInitialAdmin(String email, String name, String password) {
        String normalized = ManageAccountService.isValidEmail(email);
        String clean = ManageAccountService.text(name, "name", "el nombre del admin", 1, 100);
        ManageAccountService.validatePassword(password);
        if (password.length() < MIN_PASSWORD) {
            throw new InvalidDataException("password",
                    "La contraseña del admin debe tener al menos " + MIN_PASSWORD + " caracteres");
        }
        return admins.createIfMissing(normalized, clean, hash.hash(password));
    }

    /**
     * Solo cambia si la empresa está en el estado esperado; si ya estaba en el nuevo, no hace nada ni
     * lo registra (repetir el clic no ensucia la auditoría).
     */
    private AdminCompany changeStatus(AdminSession session, UUID companyId, CompanyStatus current,
            CompanyStatus next, String action, String detail) {
        Instant from = monthStart();
        AdminCompany company = platform.company(companyId, from)
                .orElseThrow(() -> new ResourceNotFoundException("No existe la empresa"));
        if (platform.changeStatus(companyId, current, next)) {
            platform.registerAction(session.adminId(), action, companyId, detail);
            return platform.company(companyId, from).orElse(company);
        }
        return company;
    }

    private Instant monthStart() {
        return clock.instant().atZone(ARGENTINA).withDayOfMonth(1).toLocalDate().atStartOfDay(ARGENTINA).toInstant();
    }
}
