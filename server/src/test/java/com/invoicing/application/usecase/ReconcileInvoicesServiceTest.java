package com.invoicing.application.usecase;

import com.invoicing.domain.message.Message;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.ReconcileInvoicesUseCase.Summary;
import com.invoicing.application.port.out.AuthorityAuthenticationPort;
import com.invoicing.application.port.out.NumberingLockPort;
import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.application.port.out.AuthorityInvoicingException;
import com.invoicing.application.port.out.AuthorityInvoicingPort;
import com.invoicing.application.port.out.AuthorityInvoicingPort.RegisteredVoucher;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.domain.invoice.InvoiceStatus;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.support.TestInvoices;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReconcileInvoicesServiceTest {

    private static final TenantContext CONTEXT = new TenantContext(UUID.randomUUID(), Environment.TEST);
    private static final DecryptedCredential CREDENTIAL = new DecryptedCredential(
            UUID.randomUUID(), CONTEXT.tenantId(), Environment.TEST, 20999999995L, new byte[0], new byte[0], new byte[32]);
    private static final LocalDate EXPIRY = LocalDate.of(2026, 11, 17);

    private final AuthorityInvoicingPort wsfe = mock(AuthorityInvoicingPort.class);
    private final AuthorityAuthenticationPort authentication = mock(AuthorityAuthenticationPort.class);
    private final InMemoryInvoiceRepository invoices = new InMemoryInvoiceRepository();
    private ReconcileInvoicesService service;
    private Invoice item;

    @BeforeEach
    void prepare() {
        CredentialPort credentials = (tenantId, environment) -> CREDENTIAL;
        NumberingLockPort lock = new NumberingLockPort() {
            @Override
            public <T> T runWithLock(UUID tenantId, String key, Supplier<T> action) {
                return action.get();
            }
        };
        when(authentication.getTicket(any(), any()))
                .thenReturn(new AccessTicket("T", "S", Instant.now(), Instant.now().plus(Duration.ofHours(12))));
        service = new ReconcileInvoicesService(credentials, authentication, wsfe, invoices, lock,
                Clock.systemUTC(), Duration.ofMinutes(2), 50);

        // A sent invoice whose response was lost: it stays in RECONCILING with number 42
        Invoice registered = invoices.register(CONTEXT, CREDENTIAL.id(), "key-1", TestInvoices.invoiceA());
        invoices.assignNumber(CONTEXT.tenantId(), registered.id(), 42);
        item = invoices.markForReconciliation(CONTEXT.tenantId(), registered.id(), "timeout");
    }

    @Test
    void authorizesTheInvoiceIfTheAuthorityHasItRecorded() {
        when(wsfe.query(any(), any(), anyInt(), any(), anyLong())).thenReturn(Optional.of(
                new RegisteredVoucher(42, 80, TestInvoices.RECEIVER_CUIT, TestInvoices.DATE,
                        new BigDecimal("121.00"), "76451234567890", EXPIRY)));

        Summary summary = service.reconcilePending();

        assertThat(summary).isEqualTo(new Summary(1, 0, 0));
        Invoice invoice = invoices.get(CONTEXT.tenantId(), item.id());
        assertThat(invoice.status()).isEqualTo(InvoiceStatus.AUTHORIZED);
        assertThat(invoice.cae()).isEqualTo("76451234567890");
    }

    @Test
    void releasesTheNumberIfTheAuthorityDidNotRecordIt() {
        when(wsfe.query(any(), any(), anyInt(), any(), anyLong())).thenReturn(Optional.empty());

        assertThat(service.reconcilePending()).isEqualTo(new Summary(0, 1, 0));
        Invoice invoice = invoices.get(CONTEXT.tenantId(), item.id());
        assertThat(invoice.status()).isEqualTo(InvoiceStatus.PENDING);
        assertThat(invoice.number()).isNull();
    }

    @Test
    void ifTheAuthorityDoesNotRespondTheInvoiceWaitsForTheNextRun() {
        when(wsfe.query(any(), any(), anyInt(), any(), anyLong())).thenThrow(
                new AuthorityInvoicingException(AuthorityInvoicingException.Reason.AUTHORITY_UNAVAILABLE, Message.of("wsfe.callFailed", "FECompConsultar")));

        assertThat(service.reconcilePending()).isEqualTo(new Summary(0, 0, 1));
        assertThat(invoices.get(CONTEXT.tenantId(), item.id()).status()).isEqualTo(InvoiceStatus.RECONCILING);
    }

    @Test
    void doesNotTouchFinishedInvoices() {
        invoices.registerAuthorization(CONTEXT.tenantId(), item.id(), 42, "76451234567890", EXPIRY,
                java.util.List.of());

        assertThat(service.reconcilePending()).isEqualTo(new Summary(0, 0, 0));
        verify(wsfe, never()).query(any(), any(), anyInt(), any(), anyLong());
    }

    @Test
    void ifTheClientRetriesAfterReconciliationItGetsTheAuthorizedInvoice() {
        when(wsfe.query(any(), any(), anyInt(), any(), anyLong())).thenReturn(Optional.of(
                new RegisteredVoucher(42, 80, TestInvoices.RECEIVER_CUIT, TestInvoices.DATE,
                        new BigDecimal("121.00"), "76451234567890", EXPIRY)));
        service.reconcilePending();

        Invoice repeated = invoices.register(CONTEXT, CREDENTIAL.id(), "key-1", TestInvoices.invoiceA());

        assertThat(repeated.status()).isEqualTo(InvoiceStatus.AUTHORIZED);
        assertThat(repeated.number()).isEqualTo(42);
    }
}
