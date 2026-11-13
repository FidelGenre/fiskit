package com.invoicing.presentation.rest.internal;

import com.invoicing.application.port.in.ContactUseCase;
import com.invoicing.application.port.in.ContactUseCase.ContactRequest;
import com.invoicing.application.port.in.RateLimitUseCase;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * The public site's contact form (no session, only the internal token, hence under /internal/auth) and its
 * list in the admin panel.
 */
@RestController
public class ContactController {

    private final ContactUseCase contact;
    private final RateLimitUseCase limit;

    public ContactController(ContactUseCase contact, RateLimitUseCase limit) {
        this.contact = contact;
        this.limit = limit;
    }

    @PostMapping(path = "/internal/auth/contact", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void send(@RequestBody ContactPayload payload, HttpServletRequest request) {
        limit.contact(AccountController.clientIp(request)).require();
        contact.send(payload.email(), payload.message());
    }

    @GetMapping(path = "/internal/admin/contact-requests", produces = MediaType.APPLICATION_JSON_VALUE)
    public List<ContactResponse> list() {
        return contact.recent().stream().map(ContactResponse::from).toList();
    }

    public record ContactPayload(String email, String message) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    public record ContactResponse(long id, String email, String message, Instant createdAt) {

        static ContactResponse from(ContactRequest r) {
            return new ContactResponse(r.id(), r.email(), r.message(), r.createdAt());
        }
    }
}
