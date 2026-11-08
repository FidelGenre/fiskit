package com.invoicing.application.command;

import java.util.Objects;
import java.util.UUID;

/** A dashboard user's session, already validated against the database. Works on both environments. */
public record DashboardSession(UUID tenantId, UUID userId) {

    public DashboardSession {
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(userId, "userId");
    }
}
