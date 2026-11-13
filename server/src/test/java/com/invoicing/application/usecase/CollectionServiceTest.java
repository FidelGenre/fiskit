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
import com.invoicing.application.port.out.InvoiceCollectionRepository;
import com.invoicing.application.port.out.InvoiceRepository;
import com.invoicing.application.port.out.InvoiceRepository.StoredInvoice;
import com.invoicing.application.port.out.IssuerProfileRepository;
import com.invoicing.application.port.out.NotificationSettingsRepository;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.domain.invoice.InvoiceStatus;
import com.invoicing.domain.invoice.PrintDetails;
import com.invoicing.domain.invoice.VoucherKind;
import com.invoicing.support.TestInvoices;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CollectionServiceTest {

    private static final UUID TENANT = UUID.randomUUID();
    private static final TenantContext LIVE = new TenantContext(TENANT, Environment.LIVE);
    /** 2026-11-20 at 12:00 in Argentina. */
    private static final Instant NOW = Instant.parse("2026-11-20T15:00:00Z");

    private final InvoiceRepository invoices = mock(InvoiceRepository.class);
    private final CredentialPort credentials = mock(CredentialPort.class);
    private final IssuerProfileRepository profiles = mock(IssuerProfileRepository.class);
    private final List<Email> sent = new ArrayList<>();
    private final InMemoryCollections collections = new InMemoryCollections();
    private Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private CollectionService service() {
        InvoiceDocumentService documents = new InvoiceDocumentService(invoices, credentials, profiles,
                printable -> "%PDF".getBytes(), sent::add, new EmailTemplates("FisKit", "https://fiskit.test"),
                mock(NotificationSettingsRepository.class));
        return new CollectionService(collections, invoices, documents,
                mock(com.invoicing.application.port.out.InvoiceBookRepository.class), clock);
    }

    @BeforeEach
    void prepare() {
        when(profiles.find(TENANT)).thenReturn(Optional.empty());
        when(profiles.contactEmail(TENANT)).thenReturn(Optional.of("ana@acme.test"));
        when(credentials.cuitOf(any(), any())).thenReturn(20123456786L);
    }

    @Test
    void remindsTheCustomerWithThePdfAndRepliesToTheCompany() {
        UUID id = invoice("juan@cliente.test");
        service().track(LIVE, id, LocalDate.of(2026, 11, 15), false);

        String to = service().remind(LIVE, id);

        assertThat(to).isEqualTo("juan@cliente.test");
        assertThat(sent).singleElement().satisfies(email -> {
            assertThat(email.recipient()).isEqualTo("juan@cliente.test");
            assertThat(email.replyTo()).isEqualTo("ana@acme.test");
            assertThat(email.subject()).isEqualTo("Recordatorio de pago: Factura A 00001-00000007 de CUIT 20123456786");
            assertThat(email.text()).contains("vencimiento el 15/11/2026").contains("Hola, Juan Pérez:");
            assertThat(email.attachment().fileName()).isEqualTo("factura-a-0001-00000007.pdf");
        });
        assertThat(collections.rows.get(id).remindersSent()).isEqualTo(1);
    }

    @Test
    void oneReminderADayAndNoneOncePaid() {
        UUID id = invoice("juan@cliente.test");
        service().track(LIVE, id, null, false);
        service().remind(LIVE, id);

        assertThatThrownBy(() -> service().remind(LIVE, id)).isInstanceOf(InvalidDataException.class);

        clock = Clock.fixed(NOW.plus(Duration.ofHours(25)), ZoneOffset.UTC);
        service().remind(LIVE, id);
        service().markPaid(LIVE, id, true);
        clock = Clock.fixed(NOW.plus(Duration.ofDays(3)), ZoneOffset.UTC);

        assertThatThrownBy(() -> service().remind(LIVE, id)).isInstanceOf(InvalidDataException.class);
        assertThat(sent).hasSize(2);
    }

    @Test
    void withoutTheCustomerEmailThereIsNoReminder() {
        UUID id = invoice(null);
        service().track(LIVE, id, null, false);

        assertThatThrownBy(() -> service().remind(LIVE, id)).isInstanceOf(InvalidDataException.class);
        assertThat(sent).isEmpty();
    }

    @Test
    void theAutomaticReminderNeedsADueDate() {
        UUID id = invoice("juan@cliente.test");

        assertThatThrownBy(() -> service().track(LIVE, id, null, true)).isInstanceOf(InvalidDataException.class);
    }

    @Test
    void dueAutomaticRemindersAreSentOnceAndSkippedOnesAreNotRetried() {
        UUID due = invoice("juan@cliente.test");
        UUID noEmail = invoice(null);
        service().track(LIVE, due, LocalDate.of(2026, 11, 19), true);
        service().track(LIVE, noEmail, LocalDate.of(2026, 11, 19), true);

        assertThat(service().sendDueReminders()).isEqualTo(1);
        assertThat(service().sendDueReminders()).isZero();

        assertThat(sent).singleElement().satisfies(email -> assertThat(email.recipient()).isEqualTo("juan@cliente.test"));
        assertThat(collections.rows.get(noEmail).remindersSent()).isEqualTo(1);
    }

    private UUID invoice(String email) {
        UUID id = UUID.randomUUID();
        Invoice invoice = new Invoice(id, InvoiceStatus.AUTHORIZED, 1, VoucherKind.INVOICE_A, 7L, "76451234567890",
                LocalDate.of(2026, 11, 30), List.of(), List.of());
        when(invoices.find(LIVE, id)).thenReturn(Optional.of(invoice));
        when(invoices.findStored(LIVE, id)).thenReturn(Optional.of(new StoredInvoice(invoice, UUID.randomUUID(),
                TestInvoices.invoiceA(), new PrintDetails("Juan Pérez", null, email, List.of(), null))));
        return id;
    }

    /** Keeps the rows in a map; the due query follows the same rules as the SQL one. */
    private static final class InMemoryCollections implements InvoiceCollectionRepository {

        final Map<UUID, Collection> rows = new HashMap<>();

        @Override
        public void track(UUID tenantId, UUID invoiceId, LocalDate dueDate, boolean autoRemind) {
            Collection old = rows.get(invoiceId);
            rows.put(invoiceId, new Collection(invoiceId, dueDate, autoRemind, old == null ? null : old.paidAt(),
                    old == null ? 0 : old.remindersSent(), old == null ? null : old.lastReminderAt()));
        }

        @Override
        public Optional<Collection> find(UUID tenantId, UUID invoiceId) {
            return Optional.ofNullable(rows.get(invoiceId));
        }

        @Override
        public void markPaid(UUID tenantId, UUID invoiceId, Instant paidAt) {
            Collection c = rows.get(invoiceId);
            rows.put(invoiceId, new Collection(invoiceId, c.dueDate(), c.autoRemind(), paidAt, c.remindersSent(),
                    c.lastReminderAt()));
        }

        @Override
        public void recordReminder(UUID tenantId, UUID invoiceId, Instant at) {
            Collection c = rows.get(invoiceId);
            rows.put(invoiceId, new Collection(invoiceId, c.dueDate(), c.autoRemind(), c.paidAt(),
                    c.remindersSent() + 1, at));
        }

        @Override
        public void untrack(UUID tenantId, UUID invoiceId) {
            rows.remove(invoiceId);
        }

        @Override
        public List<DueReminder> dueAutomaticReminders(LocalDate today, int limit) {
            return rows.values().stream()
                    .filter(c -> c.autoRemind() && c.paidAt() == null && c.remindersSent() == 0
                            && c.dueDate() != null && c.dueDate().isBefore(today))
                    .map(c -> new DueReminder(TENANT, c.invoiceId(), Environment.LIVE))
                    .limit(limit)
                    .toList();
        }
    }
}
