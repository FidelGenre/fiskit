package com.facturacion.application.port.out;

import com.facturacion.domain.factura.MensajeAutoridad;
import java.util.List;

/** Fallo técnico o de acceso al hablar con WSFE. Los rechazos de negocio no usan esta excepción. */
public class FacturacionAutoridadException extends RuntimeException {

    public enum Motivo {
        /** La autoridad fiscal no respondió o informó un error interno (códigos 500 a 502). */
        AUTORIDAD_NO_DISPONIBLE(true),
        /** La autoridad fiscal no aceptó el ticket o el CUIT representado (códigos 600 y 601). */
        AUTENTICACION_RECHAZADA(false),
        /** La autoridad fiscal rechazó la consulta, por ejemplo un punto de venta inexistente. */
        SOLICITUD_RECHAZADA(false),
        /** La autoridad fiscal respondió algo que no se puede interpretar. */
        RESPUESTA_INVALIDA(false),
        /** El pedido de CAE pudo haber llegado a la autoridad fiscal, pero no se conoce la respuesta. */
        RESULTADO_INCIERTO(true),
        /** Otra petición está emitiendo en el mismo punto de venta y tipo. */
        NUMERACION_OCUPADA(true);

        private final boolean reintentable;

        Motivo(boolean reintentable) {
            this.reintentable = reintentable;
        }

        public boolean reintentable() {
            return reintentable;
        }
    }

    private final Motivo motivo;
    private final List<MensajeAutoridad> errores;

    public FacturacionAutoridadException(Motivo motivo, String mensaje) {
        this(motivo, List.of(), mensaje, null);
    }

    public FacturacionAutoridadException(Motivo motivo, List<MensajeAutoridad> errores, String mensaje, Throwable causa) {
        super(mensaje, causa);
        this.motivo = motivo;
        this.errores = List.copyOf(errores);
    }

    public Motivo motivo() {
        return motivo;
    }

    /** Errores informados por la autoridad fiscal, si los hubo. */
    public List<MensajeAutoridad> errores() {
        return errores;
    }

    public boolean reintentable() {
        return motivo.reintentable();
    }
}
