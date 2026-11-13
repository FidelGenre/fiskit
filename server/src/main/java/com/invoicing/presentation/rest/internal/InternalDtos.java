package com.invoicing.presentation.rest.internal;

import com.invoicing.domain.message.Message;
import com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceEvent;
import com.invoicing.application.port.in.DashboardQueryUseCase.DashboardSummary;
import com.invoicing.application.port.in.ManageApiKeysUseCase.ApiKeySummary;
import com.invoicing.application.port.in.ManageCredentialsUseCase.CredentialSummary;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.presentation.rest.v1.dto.VoucherType;
import java.time.Instant;
import java.util.Locale;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/** JSON for the dashboard's internal API, in snake_case like the public API. */
final class InternalDtos {

    private InternalDtos() {
    }

    static Environment parseEnvironment(String value) {
        if ("test".equals(value)) {
            return Environment.TEST;
        }
        if ("live".equals(value)) {
            return Environment.LIVE;
        }
        throw new InvalidDataException("environment", Message.of("environment.invalid"));
    }

    static String environmentCode(Environment environment) {
        return environment.name().toLowerCase(Locale.ROOT);
    }

    @JsonNaming(SnakeCaseStrategy.class)
    /** @param delegated connected by delegation: without dates, it never expires */
    record CredentialResponse(String id, String environment, String cuit, Instant validFrom, Instant validUntil,
            String status, Instant createdAt, boolean delegated) {

        static CredentialResponse from(CredentialSummary c) {
            return new CredentialResponse(c.id().toString(), environmentCode(c.environment()), Long.toString(c.cuit()),
                    c.validFrom(), c.validUntil(), c.status().toLowerCase(Locale.ROOT), c.createdAt(), c.delegated());
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record ApiKeyResponse(String id, String name, String environment, String prefix, Instant createdAt,
            Instant lastUsedAt, Instant revokedAt, String secret) {

        static ApiKeyResponse from(ApiKeySummary k, String secret) {
            return new ApiKeyResponse(k.id().toString(), k.name(), environmentCode(k.environment()), k.prefix(),
                    k.createdAt(), k.lastUsedAt(), k.revokedAt(), secret);
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record CreateApiKeyRequest(String environment, String name) {
    }

    /** @param successRate from 0 to 1; null if there are no finished invoices in the period yet */
    @JsonNaming(SnakeCaseStrategy.class)
    record SummaryResponse(String environment, Instant periodStart, long invoicesAuthorized,
            long invoicesAuthorizedPrevious, long invoicesRejected, long invoicesInProgress, Double successRate,
            Double successRatePrevious, String plan, long monthlyQuota) {

        static SummaryResponse from(DashboardSummary r) {
            return new SummaryResponse(environmentCode(r.environment()), r.periodStart(), r.authorized(),
                    r.authorizedPreviousPeriod(), r.rejected(), r.inProgress(), r.successRate(),
                    r.successRatePreviousPeriod(), r.plan().code().toLowerCase(java.util.Locale.ROOT), r.monthlyQuota());
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record InvoicePageResponse(java.util.List<InvoiceRowResponse> invoices, int page, boolean hasMore) {

        static InvoicePageResponse from(com.invoicing.application.port.in.DashboardQueryUseCase.InvoicePage p) {
            return new InvoicePageResponse(p.rows().stream().map(InvoiceRowResponse::from).toList(), p.page(),
                    p.hasMore());
        }
    }

    /** @param status authorized, rejected, failed, pending, processing or reconciling */
    @JsonNaming(SnakeCaseStrategy.class)
    record InvoiceRowResponse(String id, Instant createdAt, java.time.LocalDate date, int pointOfSale,
            VoucherType voucherType, Long number, String status, String receiverDocumentType,
            String receiverDocumentNumber, java.math.BigDecimal total, String currency, String cae,
            java.time.LocalDate caeDueDate, String error, String receiverName, String receiverEmail,
            CollectionResponse collection, boolean cancelled, java.math.BigDecimal credited,
            java.math.BigDecimal debited, java.math.BigDecimal owed) {

        static InvoiceRowResponse from(com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceRow r) {
            return new InvoiceRowResponse(r.id().toString(), r.createdAt(), r.date(), r.pointOfSale(),
                    VoucherType.from(r.voucherType()), r.number(), r.status().toLowerCase(Locale.ROOT),
                    r.receiverDocumentType().name().toLowerCase(Locale.ROOT),
                    Long.toString(r.receiverDocumentNumber()), r.total(), r.currency(), r.cae(), r.caeDueDate(),
                    r.error(), r.receiverName(), r.receiverEmail(),
                    r.collection() == null ? null : CollectionResponse.from(r.collection()), r.cancelled(), r.credited(),
                    r.debited(), r.owed());
        }
    }

    /** A customer invoiced before; document_type is cuit, cuil or dni. */
    @JsonNaming(SnakeCaseStrategy.class)
    record CustomerResponse(String documentType, String documentNumber, int vatConditionId, String name,
            String email, String address, long invoices, java.math.BigDecimal invoiced, long unpaid,
            java.math.BigDecimal unpaidAmount, Instant lastInvoiceAt) {

        static CustomerResponse from(com.invoicing.application.port.in.DashboardQueryUseCase.Customer c) {
            return new CustomerResponse(c.documentType().name().toLowerCase(Locale.ROOT),
                    Long.toString(c.documentNumber()), c.vatConditionId(), c.name(), c.email(), c.address(),
                    c.invoices(), c.invoiced(), c.unpaid(), c.unpaidAmount(), c.lastInvoiceAt());
        }
    }

    /** An invoice followed for payment. @param dueDate null if it has no date; paidAt null while unpaid */
    @JsonNaming(SnakeCaseStrategy.class)
    record CollectionResponse(java.time.LocalDate dueDate, boolean autoRemind, Instant paidAt, int remindersSent,
            Instant lastReminderAt) {

        static CollectionResponse from(com.invoicing.application.port.in.DashboardQueryUseCase.Collection c) {
            return new CollectionResponse(c.dueDate(), c.autoRemind(), c.paidAt(), c.remindersSent(),
                    c.lastReminderAt());
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record EventResponse(long id, String invoiceId, Instant occurredAt, String eventType, String previousStatus,
            String newStatus, String authorityOperation, String errorCode, String message, int pointOfSale,
            VoucherType voucherType, Long number) {

        static EventResponse from(InvoiceEvent e) {
            return new EventResponse(e.id(), e.invoiceId().toString(), e.occurredAt(), e.type(),
                    lowercase(e.previousStatus()), lowercase(e.newStatus()), e.authorityOperation(), e.errorCode(),
                    e.message(), e.pointOfSale(), VoucherType.from(e.voucherType()), e.number());
        }

        private static String lowercase(String value) {
            return value == null ? null : value.toLowerCase(Locale.ROOT);
        }
    }
}
