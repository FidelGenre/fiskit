package com.facturacion.application.usecase;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.in.CredencialesInvalidasException;
import com.facturacion.application.port.in.DatosInvalidosException;
import com.facturacion.application.port.in.EmailNoVerificadoException;
import com.facturacion.application.port.in.GestionarCuentaUseCase;
import com.facturacion.application.port.in.RecursoNoEncontradoException;
import com.facturacion.application.port.out.HashContraseniaPort;
import com.facturacion.application.port.out.SesionRepository;
import com.facturacion.application.port.out.UsuarioRepository;
import com.facturacion.application.port.out.UsuarioRepository.UsuarioParaIngreso;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Cuentas del dashboard: alta de empresa, login con bloqueo por fuerza bruta y sesiones opacas.
 *
 * <p>Dashboard accounts: company sign-up, login with brute-force lockout, and opaque sessions.
 */
public class GestionarCuentaService implements GestionarCuentaUseCase {

    static final int MAXIMO_FALLOS = ControlIngreso.MAXIMO_FALLOS;
    static final Duration DURACION_BLOQUEO = ControlIngreso.DURACION_BLOQUEO;

    static final int CONTRASENIA_MINIMA = 10;
    /** Argon2 acepta cualquier largo, pero un límite evita usar el hash como vector de DoS. */
    static final int CONTRASENIA_MAXIMA = 128;

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final String PREFIJO_TOKEN = "ses_";

    private final UsuarioRepository usuarios;
    private final SesionRepository sesiones;
    private final HashContraseniaPort hash;
    private final NotificadorCuenta notificador;
    private final Clock clock;
    private final Duration duracionSesion;
    private final ControlIngreso control;

    public GestionarCuentaService(UsuarioRepository usuarios, SesionRepository sesiones, HashContraseniaPort hash,
            NotificadorCuenta notificador, Clock clock, Duration duracionSesion) {
        this.usuarios = usuarios;
        this.sesiones = sesiones;
        this.hash = hash;
        this.notificador = notificador;
        this.clock = clock;
        this.duracionSesion = duracionSesion;
        this.control = new ControlIngreso(hash, clock);
    }

    @Override
    public SesionIniciada registrar(RegistrarCuentaCommand command) {
        String empresa = texto(command.empresa(), "company_name", "el nombre de la empresa", 2, 200);
        String nombre = texto(command.nombre(), "name", "tu nombre", 1, 100);
        String email = emailValido(command.email());
        validarContrasenia(command.contrasenia());
        Perfil perfil = usuarios.registrarEmpresa(empresa, nombre, email, hash.hashear(command.contrasenia()));
        // El email de verificación queda en la cola; si el proveedor falla, se reintenta solo
        // The verification email is queued; it is retried if the provider fails
        notificador.enviarVerificacion(perfil);
        return abrirSesion(perfil);
    }

    @Override
    public SesionIniciada iniciarSesion(String email, String contrasenia) {
        String normalizado = normalizar(email);
        boolean demasiadoLarga = contrasenia != null && contrasenia.length() > CONTRASENIA_MAXIMA;
        Optional<UsuarioParaIngreso> encontrado = normalizado.isEmpty() || demasiadoLarga
                ? Optional.empty()
                : usuarios.buscarParaIngreso(normalizado);
        UUID usuarioId = control.verificar(encontrado, demasiadoLarga ? "" : contrasenia, usuarios::registrarFallo);

        usuarios.registrarIngreso(usuarioId);
        Perfil perfil = usuarios.perfil(usuarioId).orElseThrow(CredencialesInvalidasException::new);
        return abrirSesion(perfil);
    }

    @Override
    public void cerrarSesion(String tokenSesion) {
        if (tokenSesion != null && !tokenSesion.isEmpty()) {
            sesiones.revocar(AutenticarApiKeyService.sha256(tokenSesion));
        }
    }

    @Override
    public Perfil perfil(SesionPanel sesion) {
        return usuarios.perfil(sesion.usuarioId())
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el usuario de la sesión"));
    }

    @Override
    public void exigirEmailVerificado(SesionPanel sesion) {
        if (!perfil(sesion).emailVerificado()) {
            throw new EmailNoVerificadoException();
        }
    }

    private SesionIniciada abrirSesion(Perfil perfil) {
        String token = TokensAleatorios.nuevo(PREFIJO_TOKEN);
        Instant expira = clock.instant().plus(duracionSesion);
        sesiones.crear(perfil.usuarioId(), AutenticarApiKeyService.sha256(token), expira);
        return new SesionIniciada(token, expira, perfil);
    }

    /** Reglas de contraseña, compartidas con el restablecimiento y el admin. */
    static void validarContrasenia(String contrasenia) {
        if (contrasenia == null || contrasenia.length() < CONTRASENIA_MINIMA) {
            throw new DatosInvalidosException("password",
                    "La contraseña debe tener al menos " + CONTRASENIA_MINIMA + " caracteres");
        }
        if (contrasenia.length() > CONTRASENIA_MAXIMA) {
            throw new DatosInvalidosException("password",
                    "La contraseña admite hasta " + CONTRASENIA_MAXIMA + " caracteres");
        }
    }

    static String texto(String valor, String campo, String descripcion, int minimo, int maximo) {
        String limpio = valor == null ? "" : valor.strip();
        if (limpio.length() < minimo) {
            throw new DatosInvalidosException(campo, "Completá " + descripcion);
        }
        if (limpio.length() > maximo) {
            throw new DatosInvalidosException(campo, "El campo admite hasta " + maximo + " caracteres");
        }
        return limpio;
    }

    static String emailValido(String valor) {
        String email = normalizar(valor);
        if (email.length() > 254 || !EMAIL.matcher(email).matches()) {
            throw new DatosInvalidosException("email", "El email no es válido");
        }
        return email;
    }

    static String normalizar(String email) {
        return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    }
}
