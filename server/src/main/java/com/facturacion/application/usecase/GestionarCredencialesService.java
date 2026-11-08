package com.facturacion.application.usecase;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.in.DatosInvalidosException;
import com.facturacion.application.port.in.GestionarCredencialesUseCase;
import com.facturacion.application.port.out.CredencialRepository;
import com.facturacion.application.port.out.SolicitudCertificadoRepository;
import com.facturacion.application.port.out.ValidadorCertificadoPort;
import com.facturacion.application.port.out.ValidadorCertificadoPort.CertificadoInfo;
import com.facturacion.domain.factura.Cuit;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class GestionarCredencialesService implements GestionarCredencialesUseCase {

    private static final int TAMANIO_MAXIMO = 64 * 1024;

    private final ValidadorCertificadoPort validador;
    private final CredencialRepository credenciales;
    private final SolicitudCertificadoRepository solicitudes;
    private final Clock clock;

    public GestionarCredencialesService(ValidadorCertificadoPort validador, CredencialRepository credenciales,
            SolicitudCertificadoRepository solicitudes, Clock clock) {
        this.validador = validador;
        this.credenciales = credenciales;
        this.solicitudes = solicitudes;
        this.clock = clock;
    }

    @Override
    public CredencialResumen registrar(SesionPanel sesion, RegistrarCredencialCommand comando) {
        if (comando.ambiente() == null) {
            throw new DatosInvalidosException("environment", "El ambiente debe ser test o live");
        }
        long cuit = cuit(comando.cuit());
        archivo("certificate", comando.certificadoPem());
        byte[] clave = comando.clavePrivadaPem();
        boolean clavePendiente = clave == null || clave.length == 0;
        if (clavePendiente) {
            Optional<byte[]> generada = solicitudes.clavePendiente(sesion.tenantId(), comando.ambiente(), cuit, clock.instant());
            if (generada.isEmpty()) {
                throw new DatosInvalidosException("private_key",
                        "Subí la clave privada, o generá el pedido de certificado desde el asistente");
            }
            clave = generada.get();
        } else {
            archivo("private_key", clave);
        }

        CertificadoInfo info = validar(comando.certificadoPem(), clave, clavePendiente);
        if (info.cuit() == null) {
            throw new DatosInvalidosException("certificate",
                    "El certificado no informa un CUIT (SERIALNUMBER). Usá el certificado que emite la autoridad fiscal.");
        }
        if (!Objects.equals(info.cuit(), cuit)) {
            throw new DatosInvalidosException("cuit",
                    "El CUIT no coincide con el del certificado (" + info.cuit() + ")");
        }
        CredencialResumen resumen = credenciales.registrar(sesion.tenantId(), comando.ambiente(), cuit,
                comando.certificadoPem(), clave, info);
        if (clavePendiente) {
            solicitudes.borrar(sesion.tenantId(), comando.ambiente(), cuit);
        }
        return resumen;
    }

    /** Con la clave generada por nosotros, que no corresponda es un problema del certificado, no de la clave. */
    private CertificadoInfo validar(byte[] certificado, byte[] clave, boolean clavePendiente) {
        try {
            return validador.validar(certificado, clave);
        } catch (DatosInvalidosException e) {
            if (clavePendiente && "private_key".equals(e.campo())) {
                throw new DatosInvalidosException("certificate",
                        "El certificado no corresponde al último pedido generado para este CUIT. Subí el certificado que emitió la autoridad fiscal para ese pedido.");
            }
            throw e;
        }
    }

    @Override
    public List<CredencialResumen> listar(SesionPanel sesion) {
        return credenciales.listar(sesion.tenantId());
    }

    static long cuit(String texto) {
        String digitos = texto == null ? "" : texto.replaceAll("[\\s-]", "");
        if (!digitos.matches("\\d{11}") || !Cuit.esValido(Long.parseLong(digitos))) {
            throw new DatosInvalidosException("cuit", "El CUIT no es válido");
        }
        return Long.parseLong(digitos);
    }

    private static void archivo(String campo, byte[] contenido) {
        if (contenido == null || contenido.length == 0) {
            throw new DatosInvalidosException(campo, "Falta el archivo " + campo);
        }
        if (contenido.length > TAMANIO_MAXIMO) {
            throw new DatosInvalidosException(campo, "El archivo " + campo + " supera los 64 KB");
        }
    }
}
