package com.facturacion.application.port.in;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.out.FacturacionAutoridadPort.PuntoVentaAutoridad;
import com.facturacion.application.port.out.SolicitudCertificadoRepository.SolicitudPendiente;
import com.facturacion.domain.certificado.Ambiente;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Asistente para conectar una empresa con la autoridad fiscal desde el dashboard. */
public interface ConectarAutoridadUseCase {

    /**
     * Genera una clave privada, la guarda cifrada y devuelve el pedido de certificado (CSR) para subir a la
     * autoridad fiscal. Después alcanza con subir el certificado, sin la clave.
     *
     * @throws DatosInvalidosException si el CUIT, la razón social o el alias no son válidos
     */
    SolicitudCertificado generarSolicitud(SesionPanel sesion, GenerarSolicitudCommand comando);

    /** Pide un ticket de acceso con el certificado activo y consulta los puntos de venta. Nunca lanza por errores de la autoridad fiscal. */
    ResultadoConexion probarConexion(SesionPanel sesion, Ambiente ambiente);

    Configuracion configuracion(SesionPanel sesion);

    /**
     * @param puntoVenta null lo borra
     * @throws DatosInvalidosException si no está entre 1 y 99999
     */
    void guardarPuntoVentaPorDefecto(SesionPanel sesion, Ambiente ambiente, Integer puntoVenta);

    /** Para la API: el punto de venta a usar cuando la petición no lo informa. */
    Optional<Integer> puntoVentaPorDefecto(UUID tenantId, Ambiente ambiente);

    /** @param cuit tal como lo escribió el usuario; se aceptan guiones */
    record GenerarSolicitudCommand(Ambiente ambiente, String cuit, String razonSocial, String alias) {
    }

    record SolicitudCertificado(String csrPem, String nombreArchivo) {
    }

    enum EstadoPaso { OK, ERROR, OMITIDO }

    /**
     * @param clave certificate, authentication o invoicing
     * @param codigoAutoridad código de error de la autoridad fiscal, si lo informó
     */
    record PasoConexion(String clave, EstadoPaso estado, String detalle, String codigoAutoridad) {
    }

    record ResultadoConexion(boolean exitosa, List<PasoConexion> pasos, List<PuntoVentaAutoridad> puntosVenta) {

        public ResultadoConexion {
            pasos = List.copyOf(pasos);
            puntosVenta = List.copyOf(puntosVenta);
        }
    }

    record Configuracion(Map<Ambiente, Integer> puntosVentaPorDefecto, List<SolicitudPendiente> solicitudesPendientes) {

        public Configuracion {
            puntosVentaPorDefecto = Map.copyOf(puntosVentaPorDefecto);
            solicitudesPendientes = List.copyOf(solicitudesPendientes);
        }
    }
}
