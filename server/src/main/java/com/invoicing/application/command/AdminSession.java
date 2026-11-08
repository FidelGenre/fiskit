package com.invoicing.application.command;

import java.util.Objects;
import java.util.UUID;

/** A platform admin's session, already validated against the database. It belongs to no company. */
public record AdminSession(UUID adminId) {

    public AdminSession {
        Objects.requireNonNull(adminId, "adminId");
    }
}
