package com.invoicing.presentation.rest.internal;

import com.invoicing.presentation.rest.RequestLocale;
import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.ManageAccountUseCase;
import com.invoicing.application.port.in.ManageAccountUseCase.Profile;
import com.invoicing.application.port.in.ManageAccountUseCase.RegisterAccountCommand;
import com.invoicing.application.port.in.ManageAccountUseCase.StartedSession;
import com.invoicing.application.port.in.RateLimitUseCase;
import com.invoicing.application.port.in.AccountRecoveryUseCase;
import com.invoicing.presentation.security.InternalTokenFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * Dashboard accounts. /internal/auth/** only needs the internal token; /internal/account also needs a
 * session. The dashboard server keeps the session token in an httpOnly cookie.
 */
@RestController
public class AccountController {

    /**
     * The person's IP, added by the dashboard server. Trusted only because these routes require the
     * internal token: a third party cannot call them.
     */
    public static final String HEADER_CLIENT_IP = "X-Client-Ip";

    private final ManageAccountUseCase accounts;
    private final AccountRecoveryUseCase recover;
    private final RateLimitUseCase limit;

    public AccountController(ManageAccountUseCase accounts, AccountRecoveryUseCase recover,
            RateLimitUseCase limit) {
        this.accounts = accounts;
        this.recover = recover;
        this.limit = limit;
    }

    @PostMapping(path = "/internal/auth/signup", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public SessionResponse register(@RequestBody SignupRequest payload, HttpServletRequest request) {
        limit.signup(clientIp(request)).require();
        return SessionResponse.from(accounts.register(
                new RegisterAccountCommand(payload.companyName(), payload.name(), payload.email(), payload.password(),
                        RequestLocale.of(request))));
    }

    @PostMapping(path = "/internal/auth/login", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public SessionResponse startSession(@RequestBody LoginRequest payload, HttpServletRequest request) {
        limit.login(clientIp(request)).require();
        return SessionResponse.from(accounts.startSession(payload.email(), payload.password(), RequestLocale.of(request)));
    }

    @PostMapping("/internal/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void closeSession(@RequestHeader(name = InternalTokenFilter.HEADER_SESSION, required = false) String token) {
        accounts.closeSession(token);
    }

    /** Confirms the email with the link sent on sign-up. */
    @PostMapping(path = "/internal/auth/verify-email", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verifyEmail(@RequestBody TokenRequest payload, HttpServletRequest request) {
        limit.recovery(clientIp(request)).require();
        recover.verifyEmail(payload.token());
    }

    /**
     * Always returns 202 whether or not the email has an account, so it cannot be used to find out who
     * is registered.
     */
    @PostMapping(path = "/internal/auth/password/forgot", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void forgotPassword(@RequestBody ForgotPasswordRequest payload, HttpServletRequest request) {
        limit.recovery(clientIp(request)).require();
        recover.requestReset(payload.email());
    }

    @PostMapping(path = "/internal/auth/password/reset", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@RequestBody ResetPasswordRequest payload, HttpServletRequest request) {
        limit.recovery(clientIp(request)).require();
        recover.resetPassword(payload.token(), payload.password());
    }

    @GetMapping(path = "/internal/account", produces = MediaType.APPLICATION_JSON_VALUE)
    public AccountResponse account(@AuthenticationPrincipal DashboardSession session) {
        return AccountResponse.from(accounts.profile(session));
    }

    /** Sends another verification link (in case the first one did not arrive or expired). */
    @PutMapping(path = "/internal/account", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public AccountResponse updateAccount(@AuthenticationPrincipal DashboardSession session,
            @RequestBody UpdateAccountRequest payload) {
        return AccountResponse.from(accounts.updateProfile(session, payload.name(), payload.company()));
    }

    @PostMapping(path = "/internal/account/password", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> changePassword(@AuthenticationPrincipal DashboardSession session,
            @RequestBody ChangePasswordRequest payload) {
        accounts.changePassword(session, payload.currentPassword(), payload.newPassword());
        return ResponseEntity.noContent().build();
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record UpdateAccountRequest(String name, String company) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record ChangePasswordRequest(String currentPassword, String newPassword) {

        @Override
        public String toString() {
            return "ChangePasswordRequest[***]";
        }
    }

    @PostMapping("/internal/account/verification-email")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void resendVerification(@AuthenticationPrincipal DashboardSession session, HttpServletRequest request) {
        limit.recovery(clientIp(request)).require();
        recover.resendVerification(session);
    }

    static String clientIp(HttpServletRequest request) {
        String ip = request.getHeader(HEADER_CLIENT_IP);
        return ip == null || ip.isBlank() ? request.getRemoteAddr() : ip;
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record SignupRequest(String companyName, String name, String email, String password) {

        @Override
        public String toString() {
            return "SignupRequest[companyName=" + companyName + ", email=" + email + "]";
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record LoginRequest(String email, String password) {

        @Override
        public String toString() {
            return "LoginRequest[email=" + email + "]";
        }
    }

    record TokenRequest(String token) {

        @Override
        public String toString() {
            return "TokenRequest[***]";
        }
    }

    record ForgotPasswordRequest(String email) {
    }

    record ResetPasswordRequest(String token, String password) {

        @Override
        public String toString() {
            return "ResetPasswordRequest[***]";
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record AccountResponse(String userId, String name, String email, boolean emailVerified, String companyId,
            String companyName) {

        static AccountResponse from(Profile p) {
            return new AccountResponse(p.userId().toString(), p.name(), p.email(), p.emailVerified(),
                    p.tenantId().toString(), p.company());
        }
    }

    /** @param sessionToken returned only once */
    @JsonNaming(SnakeCaseStrategy.class)
    record SessionResponse(String sessionToken, Instant expiresAt, AccountResponse account) {

        static SessionResponse from(StartedSession s) {
            return new SessionResponse(s.token(), s.expires(), AccountResponse.from(s.profile()));
        }
    }
}
