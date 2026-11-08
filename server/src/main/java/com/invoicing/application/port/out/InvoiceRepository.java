package com.invoicing.application.port.out;

import com.invoicing.application.command.TenantContext;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.domain.invoice.AuthorityMessage;
import com.invoicing.domain.invoice.VoucherKind;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistencia de facturas. Cada operación confirma su propia transacción y registra el evento
 * correspondiente en el historial. Las transiciones de estado no permitidas fallan.
 */
public interface InvoiceRepository {

    /**
     * Registra la factura como PENDING, o devuelve la existente si la clave de idempotencia ya se usó
     * con los mismos datos.
     *
     * @throws IdempotenciaConflictoException si la clave ya se usó con otros datos
     */
    Invoice register(TenantContext context, UUID credentialId, String idempotencyKey, InvoiceData data);

    Invoice get(UUID tenantId, UUID invoiceId);

    /** Factura del tenant, solo si pertenece al ambiente de la petición. */
    Optional<Invoice> find(TenantContext context, UUID invoiceId);

    /** PENDING a PROCESSING, con el número que se va a pedir a la autoridad fiscal. */
    Invoice assignNumber(UUID tenantId, UUID invoiceId, long number);

    /** PROCESSING o RECONCILING a AUTHORIZED. */
    Invoice registerAuthorization(UUID tenantId, UUID invoiceId, long number, String cae,
            LocalDate caeDueDate, List<AuthorityMessage> observations);

    /** PROCESSING a REJECTED. Libera el número, que la autoridad fiscal no consumió. */
    Invoice registerRejection(UUID tenantId, UUID invoiceId, List<AuthorityMessage> errors, List<AuthorityMessage> observations);

    /** PROCESSING a RECONCILING. Conserva el número para consultarlo después. */
    Invoice markForReconciliation(UUID tenantId, UUID invoiceId, String reason);

    /** PROCESSING o RECONCILING a PENDING, cuando se sabe que la autoridad fiscal no autorizó ese número. */
    Invoice releaseNumber(UUID tenantId, UUID invoiceId, String reason);

    /** Registra un fallo en el historial sin cambiar el estado. */
    void registerFailure(UUID tenantId, UUID invoiceId, String authorityOperation, String code, String message);

    /**
     * Facturas de todos los tenants que quedaron en PROCESSING o RECONCILING sin cambios desde antes de
     * {@code antesDe}: las que pudieron llegar a la autoridad fiscal sin que se conozca el resultado.
     */
    List<InvoiceToReconcile> findToReconcile(Instant before, int limit);

    /** Lo necesario para consultar el comprobante y reconocerlo, sin depender del pedido original. */
    record InvoiceToReconcile(
            UUID tenantId,
            UUID invoiceId,
            Environment environment,
            int pointOfSale,
            VoucherKind type,
            int documentType,
            long documentNumber,
            LocalDate date,
            BigDecimal total) {
    }
}
