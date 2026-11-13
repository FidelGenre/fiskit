package com.invoicing.application.usecase;

import com.invoicing.application.port.in.ContactUseCase;
import com.invoicing.application.port.out.ContactRequestRepository;
import com.invoicing.application.port.out.EmailOutboxPort;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.domain.message.Message;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

public class ContactService implements ContactUseCase {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final int MAX_LISTED = 200;

    private final ContactRequestRepository requests;
    private final EmailOutboxPort outbox;
    private final EmailTemplates templates;
    private final String adminEmail;

    /** @param adminEmail where the messages go; empty to only store them */
    public ContactService(ContactRequestRepository requests, EmailOutboxPort outbox, EmailTemplates templates,
            String adminEmail) {
        this.requests = Objects.requireNonNull(requests, "requests");
        this.outbox = Objects.requireNonNull(outbox, "outbox");
        this.templates = Objects.requireNonNull(templates, "templates");
        this.adminEmail = adminEmail == null ? "" : adminEmail.strip();
    }

    @Override
    public void send(String email, String message) {
        String from = email == null ? "" : email.strip();
        if (from.length() > 254 || !EMAIL.matcher(from).matches()) {
            throw new InvalidDataException("email", Message.of("email.invalid"));
        }
        String text = ManageAccountService.text(message, "message", "contact.field.message", 1, MAX_MESSAGE);
        requests.save(from, text);
        if (!adminEmail.isEmpty()) {
            outbox.enqueue(templates.contactRequest(adminEmail, from, text));
        }
    }

    @Override
    public List<ContactRequest> recent() {
        return requests.recent(MAX_LISTED);
    }
}
