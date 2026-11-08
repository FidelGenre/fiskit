package com.facturacion.presentation.rest.internal;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.in.GestionarCuentaUseCase;
import com.facturacion.application.port.in.GestionarCuentaUseCase.Perfil;
import com.facturacion.application.port.in.GestionarCuentaUseCase.RegistrarCuentaCommand;
import com.facturacion.application.port.in.GestionarCuentaUseCase.SesionIniciada;
import com.facturacion.application.port.in.LimitarUsoUseCase;
import com.facturacion.application.port.in.RecuperarCuentaUseCase;
import com.facturacion.presentation.security.InternalTokenFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * Cuentas del dashboard. /internal/auth/** solo exige el token interno; /internal/account, además,
 * una sesión. El servidor del dashboard guarda el token de sesión en una cookie httpOnly.
 *
 * <p>Dashboard accounts. /internal/auth/** only needs the internal token; /internal/account also
 * needs a session. The dashboard server keeps the session token in an httpOnly cookie.
 */
@RestController
public class AccountController {

    /**
     * IP de la persona, que agrega el servidor del dashboard. Solo se confía en ella porque estas rutas
     * exigen el token interno: un tercero no puede llamarlas.
     *
     * <p>The person's IP, added by the dashboard server. Trusted only because these routes require the
     * internal token.
     */
    public static final String HEADER_IP_CLIENTE = "X-Client-Ip";

    private final GestionarCuentaUseCase cuentas;
    private final RecuperarCuentaUseCase recuperar;
    private final LimitarUsoUseCase limitar;

    public AccountController(GestionarCuentaUseCase cuentas, RecuperarCuentaUseCase recuperar,
            LimitarUsoUseCase limitar) {
        this.cuentas = cuentas;
        this.recuperar = recuperar;
        this.limitar = limitar;
    }

    @PostMapping(path = "/internal/auth/signup", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public SessionResponse registrar(@RequestBody SignupRequest pedido, HttpServletRequest request) {
        limitar.alta(ipCliente(request)).exigir();
        return SessionResponse.desde(cuentas.registrar(
                new RegistrarCuentaCommand(pedido.companyName(), pedido.name(), pedido.email(), pedido.password())));
    }

    @PostMapping(path = "/internal/auth/login", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public SessionResponse iniciarSesion(@RequestBody LoginRequest pedido, HttpServletRequest request) {
        limitar.login(ipCliente(request)).exigir();
        return SessionResponse.desde(cuentas.iniciarSesion(pedido.email(), pedido.password()));
    }

    @PostMapping("/internal/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cerrarSesion(@RequestHeader(name = InternalTokenFilter.HEADER_SESION, required = false) String token) {
        cuentas.cerrarSesion(token);
    }

    /** Confirma el email con el enlace que se mandó al registrarse. */
    @PostMapping(path = "/internal/auth/verify-email", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verificarEmail(@RequestBody TokenRequest pedido, HttpServletRequest request) {
        limitar.recuperacion(ipCliente(request)).exigir();
        recuperar.verificarEmail(pedido.token());
    }

    /**
     * Siempre responde 202, tenga o no cuenta el email: así no se puede averiguar quién está registrado.
     *
     * <p>Always 202 whether or not the email has an account, so it cannot be used to find users.
     */
    @PostMapping(path = "/internal/auth/password/forgot", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void olvideContrasenia(@RequestBody ForgotPasswordRequest pedido, HttpServletRequest request) {
        limitar.recuperacion(ipCliente(request)).exigir();
        recuperar.solicitarRestablecimiento(pedido.email());
    }

    @PostMapping(path = "/internal/auth/password/reset", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void restablecerContrasenia(@RequestBody ResetPasswordRequest pedido, HttpServletRequest request) {
        limitar.recuperacion(ipCliente(request)).exigir();
        recuperar.restablecerContrasenia(pedido.token(), pedido.password());
    }

    @GetMapping(path = "/internal/account", produces = MediaType.APPLICATION_JSON_VALUE)
    public AccountResponse cuenta(@AuthenticationPrincipal SesionPanel sesion) {
        return AccountResponse.desde(cuentas.perfil(sesion));
    }

    /** Manda otro enlace de verificación (por si el primero no llegó o venció). */
    @PostMapping("/internal/account/verification-email")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void reenviarVerificacion(@AuthenticationPrincipal SesionPanel sesion, HttpServletRequest request) {
        limitar.recuperacion(ipCliente(request)).exigir();
        recuperar.reenviarVerificacion(sesion);
    }

    static String ipCliente(HttpServletRequest request) {
        String ip = request.getHeader(HEADER_IP_CLIENTE);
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

        static AccountResponse desde(Perfil p) {
            return new AccountResponse(p.usuarioId().toString(), p.nombre(), p.email(), p.emailVerificado(),
                    p.tenantId().toString(), p.empresa());
        }
    }

    /** @param sessionToken se entrega una única vez (returned only once) */
    @JsonNaming(SnakeCaseStrategy.class)
    record SessionResponse(String sessionToken, Instant expiresAt, AccountResponse account) {

        static SessionResponse desde(SesionIniciada s) {
            return new SessionResponse(s.token(), s.expira(), AccountResponse.desde(s.perfil()));
        }
    }
}
