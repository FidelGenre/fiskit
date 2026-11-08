package com.invoicing.application.usecase;

import com.invoicing.domain.message.Message;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.command.IssueInvoiceCommand;
import com.invoicing.application.port.in.IssueResult;
import com.invoicing.application.port.out.AuthorityAuthenticationException;
import com.invoicing.application.port.out.AuthorityAuthenticationPort;
import com.invoicing.application.port.out.NumberingLockPort;
import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.application.port.out.AuthorityInvoicingException;
import com.invoicing.application.port.out.AuthorityInvoicingException.Reason;
import com.invoicing.application.port.out.AuthorityInvoicingPort;
import com.invoicing.application.port.out.AuthorityInvoicingPort.RegisteredVoucher;
import com.invoicing.application.port.out.AuthorityInvoicingPort.CaeResponse;
import com.invoicing.application.port.out.IdempotencyConflictException;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.InvoiceStatus;
import com.invoicing.domain.invoice.AuthorityMessage;
import com.invoicing.domain.invoice.VoucherKind;
import com.invoicing.support.TestInvoices;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class IssueInvoiceServiceTest {

    private static final TenantContext CONTEXT = new TenantContext(UUID.randomUUID(), Environment.TEST);
    private static final DecryptedCredential CREDENTIAL = new DecryptedCredential(
            UUID.randomUUID(), CONTEXT.tenantId(), Environment.TEST, 20999999995L, new byte[0], new byte[0], new byte[32]);
    private static final AccessTicket TICKET =
            new AccessTicket("T", "S", Instant.now(), Instant.now().plus(Duration.ofHours(12)));
    private static final InvoiceData DATA = TestInvoices.invoiceA();
    private static final LocalDate EXPIRY = LocalDate.of(2026, 11, 17);

    private final AuthorityAuthenticationPort authentication = mock(AuthorityAuthenticationPort.class);
    private final AuthorityInvoicingPort wsfe = mock(AuthorityInvoicingPort.class);
    private final InMemoryInvoiceRepository invoices = new InMemoryInvoiceRepository();
    private final List<String> lockedKeys = new ArrayList<>();
    private IssueInvoiceService service;

    @BeforeEach
    void prepare() {
        CredentialPort credentials = (tenantId, environment) -> CREDENTIAL;
        NumberingLockPort lock = new NumberingLockPort() {
            @Override
            public <T> T runWithLock(UUID tenantId, String key, Supplier<T> action) {
                lockedKeys.add(key);
                return action.get();
            }
        };
        service = new IssueInvoiceService(credentials, authentication, wsfe, invoices, lock);
        when(authentication.getTicket(any(), any())).thenReturn(TICKET);
        when(wsfe.lastAuthorized(any(), any(), anyInt(), any())).thenReturn(41L);
    }

    @Test
    void issuesWithTheNumberAfterTheLastAuthorized() {
        authorityApproves();

        IssueResult result = issue("key-1");

        assertThat(result.status()).isEqualTo(InvoiceStatus.AUTHORIZED);
        assertThat(result.number()).isEqualTo(42);
        assertThat(result.cae()).isEqualTo("76451234567890");
        assertThat(result.caeDueDate()).isEqualTo(EXPIRY);
        assertThat(lockedKeys).containsExactly("wsfe:TEST:20999999995:1:1");
        assertThat(invoices.history).containsExactly("CREATED", "PENDING->PROCESSING", "PROCESSING->AUTHORIZED");
    }

    @Test
    void authorityRejectionIsAResultAndReleasesTheNumber() {
        List<AuthorityMessage> errors = List.of(new AuthorityMessage(10013, "Invalid receiver document"));
        when(wsfe.requestCae(any(), any(), any(), anyLong()))
                .thenReturn(new CaeResponse(false, null, null, List.of(), errors));

        IssueResult result = issue("key-1");

        assertThat(result.status()).isEqualTo(InvoiceStatus.REJECTED);
        assertThat(result.number()).isNull();
        assertThat(result.errors()).isEqualTo(errors);
        assertThat(invoices.invoices.get(result.invoiceId()).number()).isNull();
    }

    @Test
    void repeatingWithTheSameKeyReturnsTheResultWithoutCallingTheAuthority() {
        authorityApproves();
        IssueResult first = issue("key-1");

        IssueResult second = issue("key-1");

        assertThat(second).isEqualTo(first);
        verify(wsfe).requestCae(any(), any(), any(), anyLong());
    }

    @Test
    void sameKeyWithOtherDataIsAConflict() {
        authorityApproves();
        issue("key-1");

        assertThatThrownBy(() -> service.issue(CONTEXT,
                new IssueInvoiceCommand("key-1", TestInvoices.invoiceA(new BigDecimal("200.00")))))
                .isInstanceOf(IdempotencyConflictException.class);
    }

    @Test
    void ifTheResponseIsLostItIsLeftToReconcileWithItsNumber() {
        when(wsfe.requestCae(any(), any(), any(), anyLong()))
                .thenThrow(new AuthorityInvoicingException(Reason.UNCERTAIN_RESULT, Message.of("wsfe.callFailed", "FECAESolicitar")));

        IssueResult result = issue("key-1");

        assertThat(result.status()).isEqualTo(InvoiceStatus.RECONCILING);
        assertThat(invoices.invoices.get(result.invoiceId()).number()).isEqualTo(42);
    }

    @Test
    void retryingAnInvoiceTheAuthorityAuthorizedRecoversItWithoutIssuingAnother() {
        when(wsfe.requestCae(any(), any(), any(), anyLong()))
                .thenThrow(new AuthorityInvoicingException(Reason.UNCERTAIN_RESULT, Message.of("wsfe.callFailed", "FECAESolicitar")));
        issue("key-1");
        when(wsfe.query(any(), any(), eq(1), eq(VoucherKind.INVOICE_A), eq(42L)))
                .thenReturn(Optional.of(new RegisteredVoucher(42, 80, TestInvoices.RECEIVER_CUIT,
                        TestInvoices.DATE, new BigDecimal("121.0"), "76451234567890", EXPIRY)));

        IssueResult result = issue("key-1");

        assertThat(result.status()).isEqualTo(InvoiceStatus.AUTHORIZED);
        assertThat(result.number()).isEqualTo(42);
        assertThat(result.cae()).isEqualTo("76451234567890");
        verify(wsfe).requestCae(any(), any(), any(), anyLong());
    }

    @Test
    void retryingAnInvoiceTheAuthorityDidNotRecordIssuesItAgain() {
        when(wsfe.requestCae(any(), any(), any(), anyLong()))
                .thenThrow(new AuthorityInvoicingException(Reason.UNCERTAIN_RESULT, Message.of("wsfe.callFailed", "FECAESolicitar")))
                .thenReturn(approved());
        issue("key-1");
        when(wsfe.query(any(), any(), anyInt(), any(), anyLong())).thenReturn(Optional.empty());

        IssueResult result = issue("key-1");

        assertThat(result.status()).isEqualTo(InvoiceStatus.AUTHORIZED);
        assertThat(invoices.history).contains("RECONCILING->PENDING");
    }

    @Test
    void ifAnotherVoucherUsedTheNumberThatCaeIsNotAssigned() {
        when(wsfe.requestCae(any(), any(), any(), anyLong()))
                .thenThrow(new AuthorityInvoicingException(Reason.UNCERTAIN_RESULT, Message.of("wsfe.callFailed", "FECAESolicitar")))
                .thenReturn(approved());
        issue("key-1");
        when(wsfe.query(any(), any(), anyInt(), any(), anyLong()))
                .thenReturn(Optional.of(new RegisteredVoucher(42, 80, 20111111112L,
                        TestInvoices.DATE, new BigDecimal("999.00"), "11111111111111", EXPIRY)));
        when(wsfe.lastAuthorized(any(), any(), anyInt(), any())).thenReturn(42L);

        IssueResult result = issue("key-1");

        assertThat(result.number()).isEqualTo(43);
        assertThat(result.cae()).isEqualTo("76451234567890");
    }

    @Test
    void ifWsaaFailsNothingIsSentAndTheInvoiceStaysPending() {
        when(authentication.getTicket(any(), any())).thenThrow(new AuthorityAuthenticationException(
                AuthorityAuthenticationException.Reason.INVALID_CREDENTIAL, "cms.cert.expired", Message.of("pem.certificate.expired", "2026-01-01"), null));

        assertThatThrownBy(() -> issue("key-1")).isInstanceOf(AuthorityAuthenticationException.class);

        verifyNoInteractions(wsfe);
        assertThat(invoices.invoices.values()).singleElement()
                .satisfies(f -> assertThat(f.status()).isEqualTo(InvoiceStatus.PENDING));
        assertThat(invoices.history).containsExactly("CREATED", "AUTHORITY_ERROR loginCms");
    }

    @Test
    void authorityInternalErrorOnCaeReleasesTheNumberAndAllowsRetry() {
        when(wsfe.requestCae(any(), any(), any(), anyLong()))
                .thenThrow(new AuthorityInvoicingException(Reason.AUTHORITY_UNAVAILABLE,
                        List.of(new AuthorityMessage(501, "Internal error")), Message.of("wsfe.internalError", "FECAESolicitar"), null))
                .thenReturn(approved());

        assertThatThrownBy(() -> issue("key-1"))
                .isInstanceOfSatisfying(AuthorityInvoicingException.class, e -> assertThat(e.retryable()).isTrue());
        assertThat(invoices.history).endsWith("PROCESSING->PENDING");

        assertThat(issue("key-1").status()).isEqualTo(InvoiceStatus.AUTHORIZED);
        verify(wsfe, never()).query(any(), any(), anyInt(), any(), anyLong());
    }

    private IssueResult issue(String key) {
        return service.issue(CONTEXT, new IssueInvoiceCommand(key, DATA));
    }

    private void authorityApproves() {
        when(wsfe.requestCae(any(), any(), any(), anyLong())).thenReturn(approved());
    }

    private static CaeResponse approved() {
        return new CaeResponse(true, "76451234567890", EXPIRY, List.of(), List.of());
    }
}
