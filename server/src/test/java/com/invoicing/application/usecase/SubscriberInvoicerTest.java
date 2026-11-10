package com.invoicing.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.invoicing.application.command.IssueInvoiceCommand;
import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.IssueInvoiceUseCase;
import com.invoicing.application.port.in.IssueResult;
import com.invoicing.application.port.out.AuthoritySettingsRepository;
import com.invoicing.application.port.out.IssuerProfileRepository;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.DocumentKind;
import com.invoicing.domain.invoice.InvoiceConcept;
import com.invoicing.domain.invoice.InvoiceStatus;
import com.invoicing.domain.invoice.IssuerProfile;
import com.invoicing.domain.invoice.VoucherKind;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class SubscriberInvoicerTest {

    private static final UUID PLATFORM = UUID.randomUUID();
    private static final UUID SUBSCRIBER = UUID.randomUUID();

    private final IssueInvoiceUseCase issue = mock(IssueInvoiceUseCase.class);
    private final AuthoritySettingsRepository settings = mock(AuthoritySettingsRepository.class);
    private final IssuerProfileRepository profiles = mock(IssuerProfileRepository.class);
    private final SubscriberInvoicer invoicer = new SubscriberInvoicer(issue, settings, profiles,
            Clock.fixed(Instant.parse("2026-11-10T15:00:00Z"), ZoneOffset.UTC), PLATFORM);

    @Test
    void aPaymentBecomesAFacturaCFromThePlatformToTheSubscriber() {
        when(settings.defaultPointOfSale(PLATFORM, Environment.LIVE)).thenReturn(Optional.of(1));
        when(profiles.find(SUBSCRIBER)).thenReturn(Optional.of(new IssuerProfile("ACME SA", null, "Calle 1",
                IssuerProfile.VatCondition.REGISTERED, null, null)));
        when(profiles.contactEmail(SUBSCRIBER)).thenReturn(Optional.of("ana@acme.test"));
        when(issue.issue(any(), any())).thenReturn(new IssueResult(UUID.randomUUID(), InvoiceStatus.AUTHORIZED, 1,
                VoucherKind.INVOICE_C, 7L, "1", LocalDate.of(2026, 11, 20), List.of(), List.of()));

        invoicer.paid(SUBSCRIBER, "rp-1", new BigDecimal("13000"), "Suscripción FisKit - plan Inicial");

        ArgumentCaptor<IssueInvoiceCommand> command = ArgumentCaptor.forClass(IssueInvoiceCommand.class);
        verify(issue).issue(org.mockito.ArgumentMatchers.eq(new TenantContext(PLATFORM, Environment.LIVE)),
                command.capture());
        IssueInvoiceCommand sent = command.getValue();
        assertThat(sent.idempotencyKey()).isEqualTo("billing:rp-1");
        assertThat(sent.data().type()).isEqualTo(VoucherKind.INVOICE_C);
        assertThat(sent.data().concept()).isEqualTo(InvoiceConcept.SERVICES);
        assertThat(sent.data().date()).isEqualTo(LocalDate.of(2026, 11, 10));
        assertThat(sent.data().receiver().documentType()).isEqualTo(DocumentKind.FINAL_CONSUMER);
        assertThat(sent.data().amounts().total()).isEqualByComparingTo("13000");
        assertThat(sent.details().receiverName()).isEqualTo("ACME SA");
        assertThat(sent.details().receiverEmail()).isEqualTo("ana@acme.test");
        assertThat(sent.details().items()).singleElement()
                .satisfies(item -> assertThat(item.description()).isEqualTo("Suscripción FisKit - plan Inicial"));
    }

    @Test
    void thePlatformItselfIsNeverInvoicedAndErrorsDoNotEscape() {
        invoicer.paid(PLATFORM, "rp-2", new BigDecimal("13000"), "x");
        verifyNoInteractions(issue);

        when(settings.defaultPointOfSale(PLATFORM, Environment.LIVE)).thenReturn(Optional.empty());
        invoicer.paid(SUBSCRIBER, "rp-3", new BigDecimal("13000"), "x");
        verifyNoInteractions(issue);
    }
}
