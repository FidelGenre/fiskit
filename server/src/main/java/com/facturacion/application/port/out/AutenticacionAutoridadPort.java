package com.facturacion.application.port.out;

import com.facturacion.domain.certificado.CredencialDescifrada;
import com.facturacion.domain.certificado.ServicioAutoridad;
import com.facturacion.domain.certificado.TicketAcceso;

public interface AutenticacionAutoridadPort {

    /**
     * Devuelve un ticket utilizable, reutilizando el guardado mientras siga vigente.
     * No debe llamarse dentro de una transacción que dependa del resultado de la autoridad fiscal.
     *
     * @throws AutenticacionAutoridadException si no se puede obtener un ticket
     */
    TicketAcceso obtenerTicket(CredencialDescifrada credencial, ServicioAutoridad servicio);
}
