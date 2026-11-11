package com.invoicing.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.application.port.out.EmailOutboxPort.Email;
import com.invoicing.application.port.out.InvoiceRepository;
import com.invoicing.application.port.out.InvoiceRepository.StoredInvoice;
import com.invoicing.application.port.out.IssuerProfileRepository;
import com.invoicing.application.port.out.NotificationSettingsRepository;
import com.invoicing.application.port.out.NotificationSettingsRepository.Settings;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.AuthorityMessage;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.domain.invoice.InvoiceStatus;
import com.invoicing.domain.invoice.VoucherKind;
import com.invoicing.support.TestInvoices;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InvoiceNotificationsTest {

    private static final UUID TENANT = UUID.randomUUID();
    private static final TenantContext LIVE = new TenantContext(TENANT, Environment.LIVE);
    private static final TenantContext TEST = new TenantContext(TENANT, Environment.TEST);

    private final InvoiceRepository invoices = mock(InvoiceRepository.class);
    private final CredentialPort credentials = mock(CredentialPort.class);
    private final IssuerProfileRepository profiles = mock(IssuerProfileRepository.class);
    private final NotificationSettingsRepository notifications = mock(NotificationSettingsRepository.class);
    private final List<Email> sent = new ArrayList<>();
    private final InvoiceDocumentService service = new InvoiceDocumentService(invoices, credentials, profiles,
            printable -> "%PDF".getBytes(), sent::add, new EmailTemplates("FisKit", "https://fiskit.test"), notifications);

    @BeforeEach
    void prepare() {
        when(profiles.find(TENANT)).thenReturn(Optional.empty());
        when(profiles.contactEmail(TENANT)).thenReturn(Optional.of("ana@acme.test"));
        when(credentials.cuitOf(any(), any())).thenReturn(20123456786L);
    }

    @Test
    void aLiveAuthorizedInvoiceSendsTheCompanyACopyWithThePdfWhenAskedFor() {
        UUID id = stored(LIVE, InvoiceStatus.AUTHORIZED, List.of());
        when(notifications.find(TENANT)).thenReturn(new Settings(true, "facturas@acme.test", true));

        service.authorized(LIVE, id);

        assertThat(sent).singleElement().satisfies(email -> {
            assertThat(email.recipient()).isEqualTo("facturas@acme.test");
            assertThat(email.subject()).isEqualTo("Copia: Factura A 00001-00000007 por $ 121,00");
            assertThat(email.attachment().fileName()).isEqualTo("factura-a-0001-00000007.pdf");
        });
    }

    @Test
    void noCopiesForTestInvoicesOrWhenTurnedOff() {
        UUID test = stored(TEST, InvoiceStatus.AUTHORIZED, List.of());
        when(notifications.find(TENANT)).thenReturn(new Settings(true, null, true));
        service.authorized(TEST, test);

        UUID live = stored(LIVE, InvoiceStatus.AUTHORIZED, List.of());
        when(notifications.find(TENANT)).thenReturn(Settings.DEFAULT);
        service.authorized(LIVE, live);

        assertThat(sent).isEmpty();
    }

    @Test
    void aRejectedLiveInvoiceAlertsTheCompanyWithTheReasons() {
        UUID id = stored(LIVE, InvoiceStatus.REJECTED, List.of(new AuthorityMessage(10013, "Documento inválido")));
        when(notifications.find(TENANT)).thenReturn(Settings.DEFAULT);

        service.failed(LIVE, id);

        assertThat(sent).singleElement().satisfies(email -> {
            assertThat(email.recipient()).isEqualTo("ana@acme.test");
            assertThat(email.subject()).isEqualTo("No se pudo emitir una factura A por $ 121,00");
            assertThat(email.text()).contains("10013: Documento inválido");
        });
    }

    @Test
    void anInvalidCopyEmailIsRejected() {
        assertThatThrownBy(() -> service.saveNotifications(TENANT, new Settings(true, "no-es-un-email", true)))
                .isInstanceOf(InvalidDataException.class);
    }

    private UUID stored(TenantContext context, InvoiceStatus status, List<AuthorityMessage> errors) {
        UUID id = UUID.randomUUID();
        Invoice invoice = new Invoice(id, status, 1, VoucherKind.INVOICE_A, 7L,
                status == InvoiceStatus.AUTHORIZED ? "76451234567890" : null,
                status == InvoiceStatus.AUTHORIZED ? LocalDate.of(2026, 11, 20) : null, List.of(), errors);
        when(invoices.findStored(context, id))
                .thenReturn(Optional.of(new StoredInvoice(invoice, UUID.randomUUID(), TestInvoices.invoiceA(), null)));
        return id;
    }
}
