package com.invoicing.application.port.out;

import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.AuthorityMessage;
import com.invoicing.domain.invoice.VoucherKind;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Facturación electrónica de la autoridad fiscal (WSFEv1). Todas las operaciones fallan con {@link FacturacionAutoridadException}. */
public interface AuthorityInvoicingPort {

    /** Último número autorizado para el punto de venta y tipo; 0 si todavía no hay ninguno. */
    long lastAuthorized(AccessTicket ticket, DecryptedCredential credential, int pointOfSale, VoucherKind type);

    /**
     * Pide el CAE de un comprobante. Un rechazo de la autoridad fiscal vuelve como respuesta no aprobada; la
     * excepción con motivo RESULTADO_INCIERTO indica que la autoridad fiscal pudo haberlo autorizado.
     */
    CaeResponse requestCae(
            AccessTicket ticket, DecryptedCredential credential, InvoiceData data, long number);

    /** Comprobante autorizado con ese número, o vacío si la autoridad fiscal no lo tiene registrado. */
    Optional<RegisteredVoucher> query(
            AccessTicket ticket, DecryptedCredential credential, int pointOfSale, VoucherKind type, long number);

    /** Puntos de venta que la empresa dio de alta para web services. En homologación la lista suele venir vacía. */
    List<AuthorityPointOfSale> pointsOfSale(AccessTicket ticket, DecryptedCredential credential);

    /**
     * @param tipoEmision por ejemplo CAE o CAEA
     * @param baja fecha de baja, o null si sigue vigente
     */
    record AuthorityPointOfSale(int number, String emissionType, boolean blocked, LocalDate dropped) {

        public boolean enabled() {
            return !blocked && dropped == null;
        }
    }

    record CaeResponse(
            boolean approved,
            String cae,
            LocalDate caeDueDate,
            List<AuthorityMessage> observations,
            List<AuthorityMessage> errors) {

        public CaeResponse {
            observations = List.copyOf(observations);
            errors = List.copyOf(errors);
        }
    }

    record RegisteredVoucher(
            long number,
            int documentType,
            long documentNumber,
            LocalDate date,
            BigDecimal total,
            String cae,
            LocalDate caeDueDate) {
    }
}
