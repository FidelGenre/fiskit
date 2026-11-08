package com.facturacion.application.usecase;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.in.ConectarAutoridadUseCase;
import com.facturacion.application.port.in.DatosInvalidosException;
import com.facturacion.application.port.in.GestionarCredencialesUseCase.CredencialResumen;
import com.facturacion.application.port.out.AutenticacionAutoridadException;
import com.facturacion.application.port.out.AutenticacionAutoridadPort;
import com.facturacion.application.port.out.ConfiguracionAutoridadRepository;
import com.facturacion.application.port.out.CredencialNoConfiguradaException;
import com.facturacion.application.port.out.CredencialPort;
import com.facturacion.application.port.out.CredencialRepository;
import com.facturacion.application.port.out.FacturacionAutoridadException;
import com.facturacion.application.port.out.FacturacionAutoridadPort;
import com.facturacion.application.port.out.FacturacionAutoridadPort.PuntoVentaAutoridad;
import com.facturacion.application.port.out.GeneradorSolicitudCertificadoPort;
import com.facturacion.application.port.out.GeneradorSolicitudCertificadoPort.SolicitudGenerada;
import com.facturacion.application.port.out.SolicitudCertificadoRepository;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.domain.certificado.CredencialDescifrada;
import com.facturacion.domain.certificado.ServicioAutoridad;
import com.facturacion.domain.certificado.TicketAcceso;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

public class ConectarAutoridadService implements ConectarAutoridadUseCase {

    /** Tiempo para tramitar el certificado; pasado ese plazo hay que generar otro pedido. */
    static final Duration VIGENCIA_SOLICITUD = Duration.ofDays(30);

    private static final Pattern ALIAS = Pattern.compile("[A-Za-z0-9]{1,30}");
    private static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final GeneradorSolicitudCertificadoPort generador;
    private final SolicitudCertificadoRepository solicitudes;
    private final ConfiguracionAutoridadRepository configuracion;
    private final CredencialPort credenciales;
    private final CredencialRepository resumenes;
    private final AutenticacionAutoridadPort autenticacion;
    private final FacturacionAutoridadPort facturacion;
    private final Clock clock;

    public ConectarAutoridadService(GeneradorSolicitudCertificadoPort generador, SolicitudCertificadoRepository solicitudes,
            ConfiguracionAutoridadRepository configuracion, CredencialPort credenciales, CredencialRepository resumenes,
            AutenticacionAutoridadPort autenticacion, FacturacionAutoridadPort facturacion, Clock clock) {
        this.generador = generador;
        this.solicitudes = solicitudes;
        this.configuracion = configuracion;
        this.credenciales = credenciales;
        this.resumenes = resumenes;
        this.autenticacion = autenticacion;
        this.facturacion = facturacion;
        this.clock = clock;
    }

    @Override
    public SolicitudCertificado generarSolicitud(SesionPanel sesion, GenerarSolicitudCommand comando) {
        Ambiente ambiente = ambiente(comando.ambiente());
        long cuit = GestionarCredencialesService.cuit(comando.cuit());
        String razonSocial = comando.razonSocial() == null ? "" : comando.razonSocial().strip();
        if (razonSocial.isEmpty() || razonSocial.length() > 100 || razonSocial.chars().anyMatch(Character::isISOControl)) {
            throw new DatosInvalidosException("company_name", "Escribí la razón social, de hasta 100 caracteres");
        }
        String alias = comando.alias() == null ? "" : comando.alias().strip();
        if (!ALIAS.matcher(alias).matches()) {
            throw new DatosInvalidosException("alias", "El alias lleva solo letras y números, sin espacios, hasta 30");
        }

        SolicitudGenerada generada = generador.generar(cuit, razonSocial, alias);
        solicitudes.guardar(sesion.tenantId(), ambiente, cuit, alias, generada.clavePrivadaPem(),
                clock.instant().plus(VIGENCIA_SOLICITUD));
        return new SolicitudCertificado(new String(generada.csrPem(), StandardCharsets.US_ASCII),
                alias + "-" + cuit + ".csr");
    }

    @Override
    public ResultadoConexion probarConexion(SesionPanel sesion, Ambiente ambiente) {
        ambiente(ambiente);
        List<PasoConexion> pasos = new ArrayList<>();

        CredencialDescifrada credencial;
        try {
            credencial = credenciales.obtenerActiva(sesion.tenantId(), ambiente);
        } catch (CredencialNoConfiguradaException e) {
            pasos.add(error("certificate", "Todavía no subiste un certificado para " + nombre(ambiente) + ".", null));
            return fallida(pasos, "authentication", "invoicing");
        }
        pasos.add(ok("certificate", descripcion(sesion, credencial)));

        TicketAcceso ticket;
        try {
            ticket = autenticacion.obtenerTicket(credencial, ServicioAutoridad.WSFE);
        } catch (AutenticacionAutoridadException e) {
            pasos.add(error("authentication", mensaje(e, ambiente), e.codigoAutoridad()));
            return fallida(pasos, "invoicing");
        }
        pasos.add(ok("authentication", "La autoridad fiscal aceptó el certificado y entregó el permiso de acceso."));

        List<PuntoVentaAutoridad> puntos;
        try {
            puntos = facturacion.puntosVenta(ticket, credencial);
        } catch (FacturacionAutoridadException e) {
            pasos.add(error("invoicing", mensaje(e, credencial.cuit()), codigo(e)));
            return new ResultadoConexion(false, pasos, List.of());
        }
        long habilitados = puntos.stream().filter(PuntoVentaAutoridad::habilitado).count();
        if (habilitados > 0) {
            pasos.add(ok("invoicing", habilitados == 1
                    ? "Hay 1 punto de venta habilitado para web services."
                    : "Hay " + habilitados + " puntos de venta habilitados para web services."));
        } else if (ambiente == Ambiente.TEST) {
            pasos.add(ok("invoicing",
                    "Facturación electrónica responde. En homologación podés usar cualquier punto de venta, por ejemplo el 1."));
        } else {
            pasos.add(error("invoicing",
                    "No hay puntos de venta habilitados para web services. Creá uno en \"Administración de puntos de venta y domicilios\", eligiendo el sistema de facturación por web services.",
                    null));
            return new ResultadoConexion(false, pasos, puntos);
        }
        return new ResultadoConexion(true, pasos, puntos);
    }

    @Override
    public Configuracion configuracion(SesionPanel sesion) {
        Map<Ambiente, Integer> puntos = new EnumMap<>(Ambiente.class);
        for (Ambiente ambiente : Ambiente.values()) {
            configuracion.puntoVentaPorDefecto(sesion.tenantId(), ambiente).ifPresent(p -> puntos.put(ambiente, p));
        }
        return new Configuracion(puntos, solicitudes.pendientes(sesion.tenantId(), clock.instant()));
    }

    @Override
    public void guardarPuntoVentaPorDefecto(SesionPanel sesion, Ambiente ambiente, Integer puntoVenta) {
        ambiente(ambiente);
        if (puntoVenta != null && (puntoVenta < 1 || puntoVenta > 99_999)) {
            throw new DatosInvalidosException("default_point_of_sale", "El punto de venta debe estar entre 1 y 99999");
        }
        configuracion.guardarPuntoVentaPorDefecto(sesion.tenantId(), ambiente, puntoVenta);
    }

    @Override
    public Optional<Integer> puntoVentaPorDefecto(java.util.UUID tenantId, Ambiente ambiente) {
        return configuracion.puntoVentaPorDefecto(tenantId, ambiente);
    }

    private String descripcion(SesionPanel sesion, CredencialDescifrada credencial) {
        Optional<Instant> vence = resumenes.listar(sesion.tenantId()).stream()
                .filter(c -> c.id().equals(credencial.id()))
                .map(CredencialResumen::validoHasta)
                .findFirst();
        String base = "Certificado del CUIT " + credencial.cuit();
        return vence.map(v -> base + ", vence el " + FECHA.format(LocalDate.ofInstant(v, ARGENTINA)) + ".").orElse(base + ".");
    }

    private static String mensaje(AutenticacionAutoridadException e, Ambiente ambiente) {
        String codigo = e.codigoAutoridad() == null ? "" : " (" + e.codigoAutoridad() + ")";
        return switch (e.motivo()) {
            case SERVICIO_NO_AUTORIZADO -> ambiente == Ambiente.TEST
                    ? "El certificado no tiene autorizado el servicio de facturación electrónica (wsfe). Autorizalo en WSASS, en \"Crear autorización a servicio\"."
                    : "El certificado no tiene autorizado el servicio de facturación electrónica (wsfe). Autorizalo en el Administrador de Relaciones de Clave Fiscal.";
            case CREDENCIAL_INVALIDA -> "cms.cert.untrusted".equals(e.codigoAutoridad())
                    ? "La autoridad fiscal no reconoce el certificado (cms.cert.untrusted): no lo emitió ella para "
                            + nombre(ambiente) + ". Revisá que sea de " + nombre(ambiente) + " y no del otro ambiente."
                    : "La autoridad fiscal rechazó el certificado" + codigo
                    + ". Revisá que sea de " + nombre(ambiente) + " y que no esté vencido ni revocado.";
            case TICKET_YA_EMITIDO -> "La autoridad fiscal ya entregó un permiso vigente para este certificado a otro sistema. "
                    + "Usá un certificado exclusivo para este servicio, o probá de nuevo más tarde.";
            case SOLICITUD_RECHAZADA -> "La autoridad fiscal rechazó el pedido de acceso" + codigo + ". Probá de nuevo en unos minutos.";
            case AUTORIDAD_NO_DISPONIBLE -> "La autoridad fiscal no respondió. Probá de nuevo en unos minutos.";
            case RESPUESTA_INVALIDA -> "La autoridad fiscal respondió algo que no pudimos interpretar. Probá de nuevo en unos minutos.";
        };
    }

    private static String mensaje(FacturacionAutoridadException e, long cuit) {
        return switch (e.motivo()) {
            case AUTENTICACION_RECHAZADA -> "La autoridad fiscal no deja operar con el CUIT " + cuit
                    + " con este certificado. Si el certificado es de otra persona, el CUIT tiene que delegarle el servicio wsfe.";
            case AUTORIDAD_NO_DISPONIBLE -> "Facturación electrónica no respondió. Probá de nuevo en unos minutos.";
            default -> e.errores().isEmpty()
                    ? "Facturación electrónica rechazó la consulta. Probá de nuevo en unos minutos."
                    : "Facturación electrónica rechazó la consulta: " + e.errores().getFirst().mensaje();
        };
    }

    private static String codigo(FacturacionAutoridadException e) {
        return e.errores().isEmpty() ? null : Integer.toString(e.errores().getFirst().codigo());
    }

    private static ResultadoConexion fallida(List<PasoConexion> pasos, String... omitidos) {
        for (String clave : omitidos) {
            pasos.add(new PasoConexion(clave, EstadoPaso.OMITIDO, null, null));
        }
        return new ResultadoConexion(false, pasos, List.of());
    }

    private static PasoConexion ok(String clave, String detalle) {
        return new PasoConexion(clave, EstadoPaso.OK, detalle, null);
    }

    private static PasoConexion error(String clave, String detalle, String codigo) {
        return new PasoConexion(clave, EstadoPaso.ERROR, detalle, codigo);
    }

    private static Ambiente ambiente(Ambiente ambiente) {
        if (ambiente == null) {
            throw new DatosInvalidosException("environment", "El ambiente debe ser test o live");
        }
        return ambiente;
    }

    private static String nombre(Ambiente ambiente) {
        return ambiente == Ambiente.LIVE ? "producción" : "homologación";
    }
}
