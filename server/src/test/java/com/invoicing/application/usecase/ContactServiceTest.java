package com.invoicing.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.invoicing.application.port.in.ContactUseCase.ContactRequest;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.out.ContactRequestRepository;
import com.invoicing.application.port.out.EmailOutboxPort.Email;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ContactServiceTest {

    private final List<ContactRequest> stored = new ArrayList<>();
    private final List<Email> sent = new ArrayList<>();
    private final ContactRequestRepository repository = new ContactRequestRepository() {
        @Override
        public void save(String email, String message) {
            stored.add(new ContactRequest(stored.size() + 1, email, message, Instant.EPOCH));
        }

        @Override
        public List<ContactRequest> recent(int limit) {
            return stored;
        }
    };
    private final EmailTemplates templates = new EmailTemplates("FisKit", "https://fiskit.com.ar");

    @Test
    void storesTheMessageAndEmailsItWithRepliesToTheSender() {
        var service = new ContactService(repository, sent::add, templates, "admin@example.com");

        service.send("  ana@shop.com ", "Tenemos 4 CUIT y unas 8000 facturas por mes <b>");

        assertThat(stored).singleElement().satisfies(r -> {
            assertThat(r.email()).isEqualTo("ana@shop.com");
            assertThat(r.message()).startsWith("Tenemos 4 CUIT");
        });
        assertThat(sent).singleElement().satisfies(email -> {
            assertThat(email.recipient()).isEqualTo("admin@example.com");
            assertThat(email.replyTo()).isEqualTo("ana@shop.com");
            assertThat(email.subject()).contains("ana@shop.com");
            assertThat(email.text()).contains("8000 facturas");
            // What the person typed never becomes HTML
            assertThat(email.html()).contains("&lt;b&gt;").doesNotContain("<b>");
        });
    }

    @Test
    void withoutAnAdminEmailItIsOnlyStored() {
        var service = new ContactService(repository, sent::add, templates, " ");

        service.send("ana@shop.com", "Hola");

        assertThat(stored).hasSize(1);
        assertThat(sent).isEmpty();
    }

    @Test
    void rejectsAnInvalidEmailOrAnEmptyMessage() {
        var service = new ContactService(repository, sent::add, templates, "admin@example.com");

        assertThatThrownBy(() -> service.send("not-an-email", "Hola"))
                .isInstanceOfSatisfying(InvalidDataException.class, e -> assertThat(e.field()).isEqualTo("email"));
        assertThatThrownBy(() -> service.send("ana@shop.com", "   "))
                .isInstanceOfSatisfying(InvalidDataException.class, e -> assertThat(e.field()).isEqualTo("message"));
        assertThat(stored).isEmpty();
        assertThat(sent).isEmpty();
    }
}
