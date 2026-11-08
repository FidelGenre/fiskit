package com.facturacion.application.port.out;

/** Fallo al obtener un ticket de acceso. El motivo no depende del transporte SOAP. */
public class AutenticacionAutoridadException extends RuntimeException {

    public enum Motivo {
        /** Certificado o clave inválidos, vencidos o rechazados por la autoridad fiscal. */
        CREDENCIAL_INVALIDA(false),
        /** El certificado no tiene el servicio autorizado en la autoridad fiscal. */
        SERVICIO_NO_AUTORIZADO(false),
        /** La autoridad fiscal ya emitió un ticket vigente y no tenemos una copia utilizable. */
        TICKET_YA_EMITIDO(false),
        /** La autoridad fiscal rechazó el pedido, por ejemplo por desfase del reloj. */
        SOLICITUD_RECHAZADA(false),
        /** La autoridad fiscal no respondió o informó una indisponibilidad temporal. */
        AUTORIDAD_NO_DISPONIBLE(true),
        /** La autoridad fiscal respondió algo que no se puede interpretar. */
        RESPUESTA_INVALIDA(false);

        private final boolean reintentable;

        Motivo(boolean reintentable) {
            this.reintentable = reintentable;
        }

        public boolean reintentable() {
            return reintentable;
        }
    }

    private final Motivo motivo;
    private final String codigoAutoridad;

    public AutenticacionAutoridadException(Motivo motivo, String mensaje) {
        this(motivo, null, mensaje, null);
    }

    public AutenticacionAutoridadException(Motivo motivo, String mensaje, Throwable causa) {
        this(motivo, null, mensaje, causa);
    }

    public AutenticacionAutoridadException(Motivo motivo, String codigoAutoridad, String mensaje, Throwable causa) {
        super(mensaje, causa);
        this.motivo = motivo;
        this.codigoAutoridad = codigoAutoridad;
    }

    public Motivo motivo() {
        return motivo;
    }

    /** Código de error de WSAA, por ejemplo cms.cert.expired. Es null si la autoridad fiscal no lo informó. */
    public String codigoAutoridad() {
        return codigoAutoridad;
    }

    public boolean reintentable() {
        return motivo.reintentable();
    }
}
