package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.port.in.ContactUseCase.ContactRequest;
import com.invoicing.application.port.out.ContactRequestRepository;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Messages from the contact form: not tied to any company. */
@Repository
public class ContactRequestJdbcRepository implements ContactRequestRepository {

    private final JdbcClient jdbc;

    public ContactRequestJdbcRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(String email, String message) {
        jdbc.sql("INSERT INTO contact_requests (email, message) VALUES (:email, :message)")
                .param("email", email)
                .param("message", message)
                .update();
    }

    @Override
    public List<ContactRequest> recent(int limit) {
        return jdbc.sql("SELECT id, email, message, created_at FROM contact_requests ORDER BY id DESC LIMIT :limit")
                .param("limit", limit)
                .query((rs, row) -> new ContactRequest(rs.getLong("id"), rs.getString("email"), rs.getString("message"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()))
                .list();
    }
}
