package com.invoicing.application.port.in;

import java.time.Instant;
import java.util.List;

/** Messages from people who want to talk before signing up, for example about the Enterprise plan. */
public interface ContactUseCase {

    int MAX_MESSAGE = 4000;

    /** Stores the message and emails it to the platform admin, with replies going to the sender. */
    void send(String email, String message);

    /** The latest messages, newest first, for the admin panel. */
    List<ContactRequest> recent();

    record ContactRequest(long id, String email, String message, Instant createdAt) {
    }
}
