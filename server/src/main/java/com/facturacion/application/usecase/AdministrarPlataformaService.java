package com.facturacion.application.usecase;

import com.facturacion.application.command.SesionAdmin;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase;
import com.facturacion.application.port.in.CredencialesInvalidasException;
import com.facturacion.application.port.in.DatosInvalidosException;
import com.facturacion.application.port.in.RecursoNoEncontradoException;
import com.facturacion.application.port.out.AdminRepository;
import com.facturacion.application.port.out.HashContraseniaPort;
import com.facturacion.application.port.out.PlataformaRepository;
import com.facturacion.application.port.out.UsuarioRepository.UsuarioParaIngreso;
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
public class AdministrarPlataformaService implements AdministrarPlataformaUseCase {

    /** Más larga que la de las empresas: la cuenta de admin es la más sensible del sistema. */
    static final int CONTRASENIA_MINIMA = 12;
    static final int MAXIMO_EMPRESAS = 200;
    static final int MAXIMO_ACCIONES = 100;
    private static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");
    private static final String PREFIJO_TOKEN = "adm_";
    private static final int LARGO_MAXIMO_TOKEN = 128;

    static final String ACCION_INGRESO = "LOGIN";
    static final String ACCION_SUSPENDER = "SUSPEND_COMPANY";
    static final String ACCION_REACTIVAR = "REACTIVATE_COMPANY";

    private final AdminRepository admins;
    private final PlataformaRepository plataforma;
    private final HashContraseniaPort hash;
    private final Clock clock;
    private final Duration duracionSesion;
    private final ControlIngreso control;

    public AdministrarPlataformaService(AdminRepository admins, PlataformaRepository plataforma,
            HashContraseniaPort hash, Clock clock, Duration duracionSesion) {
        this.admins = admins;
        this.plataforma = plataforma;
        this.hash = hash;
        this.clock = clock;
        this.duracionSesion = duracionSesion;
        this.control = new ControlIngreso(hash, clock);
    }

    @Override
    public SesionAdminIniciada iniciarSesion(String email, String contrasenia) {
        String normalizado = GestionarCuentaService.normalizar(email);
        boolean demasiadoLarga = contrasenia != null && contrasenia.length() > GestionarCuentaService.CONTRASENIA_MAXIMA;
        Optional<UsuarioParaIngreso> encontrado = normalizado.isEmpty() || demasiadoLarga
                ? Optional.empty()
                : admins.buscarParaIngreso(normalizado);
        UUID adminId = control.verificar(encontrado, demasiadoLarga ? "" : contrasenia, admins::registrarFallo);

        admins.registrarIngreso(adminId);
        PerfilAdmin perfil = admins.perfil(adminId).orElseThrow(CredencialesInvalidasException::new);
        String token = TokensAleatorios.nuevo(PREFIJO_TOKEN);
        Instant expira = clock.instant().plus(duracionSesion);
        admins.crearSesion(adminId, AutenticarApiKeyService.sha256(token), expira);
        plataforma.registrarAccion(adminId, ACCION_INGRESO, null, null);
        return new SesionAdminIniciada(token, expira, perfil);
    }

    @Override
    public void cerrarSesion(String tokenSesion) {
        if (tokenSesion != null && !tokenSesion.isEmpty()) {
            admins.revocarSesion(AutenticarApiKeyService.sha256(tokenSesion));
        }
    }

    @Override
    public Optional<SesionAdmin> sesion(String tokenSesion) {
        if (tokenSesion == null || tokenSesion.isEmpty() || tokenSesion.length() > LARGO_MAXIMO_TOKEN) {
            return Optional.empty();
        }
        return admins.buscarSesionVigente(AutenticarApiKeyService.sha256(tokenSesion), clock.instant());
    }

    @Override
    public PerfilAdmin perfil(SesionAdmin sesion) {
        return admins.perfil(sesion.adminId())
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el admin de la sesión"));
    }

    @Override
    public ResumenPlataforma resumen() {
        return plataforma.resumen(inicioMes());
    }

    @Override
    public List<EmpresaAdmin> empresas(String busqueda) {
        String texto = busqueda == null ? "" : busqueda.strip();
        return plataforma.empresas(texto.length() > 100 ? texto.substring(0, 100) : texto, inicioMes(),
                MAXIMO_EMPRESAS);
    }

    @Override
    public EmpresaAdmin suspender(SesionAdmin sesion, UUID empresaId, String motivo) {
        String detalle = GestionarCuentaService.texto(motivo, "reason", "el motivo de la suspensión", 3, 500);
        return cambiarEstado(sesion, empresaId, EstadoEmpresa.ACTIVA, EstadoEmpresa.SUSPENDIDA, ACCION_SUSPENDER,
                detalle);
    }

    @Override
    public EmpresaAdmin reactivar(SesionAdmin sesion, UUID empresaId) {
        return cambiarEstado(sesion, empresaId, EstadoEmpresa.SUSPENDIDA, EstadoEmpresa.ACTIVA, ACCION_REACTIVAR,
                null);
    }

    @Override
    public List<AccionAdmin> actividad() {
        return plataforma.acciones(MAXIMO_ACCIONES);
    }

    @Override
    public boolean crearAdminInicial(String email, String nombre, String contrasenia) {
        String normalizado = GestionarCuentaService.emailValido(email);
        String limpio = GestionarCuentaService.texto(nombre, "name", "el nombre del admin", 1, 100);
        GestionarCuentaService.validarContrasenia(contrasenia);
        if (contrasenia.length() < CONTRASENIA_MINIMA) {
            throw new DatosInvalidosException("password",
                    "La contraseña del admin debe tener al menos " + CONTRASENIA_MINIMA + " caracteres");
        }
        return admins.crearSiNoExiste(normalizado, limpio, hash.hashear(contrasenia));
    }

    /**
     * Solo cambia si la empresa está en el estado esperado; si ya estaba en el nuevo, no hace nada ni
     * lo registra (repetir el clic no ensucia la auditoría).
     */
    private EmpresaAdmin cambiarEstado(SesionAdmin sesion, UUID empresaId, EstadoEmpresa actual,
            EstadoEmpresa nuevo, String accion, String detalle) {
        Instant desde = inicioMes();
        EmpresaAdmin empresa = plataforma.empresa(empresaId, desde)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe la empresa"));
        if (plataforma.cambiarEstado(empresaId, actual, nuevo)) {
            plataforma.registrarAccion(sesion.adminId(), accion, empresaId, detalle);
            return plataforma.empresa(empresaId, desde).orElse(empresa);
        }
        return empresa;
    }

    private Instant inicioMes() {
        return clock.instant().atZone(ARGENTINA).withDayOfMonth(1).toLocalDate().atStartOfDay(ARGENTINA).toInstant();
    }
}
