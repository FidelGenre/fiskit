package com.invoicing.application.port.in;

import com.invoicing.application.command.DashboardSession;
import java.util.Optional;

/**
 * Authenticates calls from the dashboard server (backend-for-frontend pattern) on two levels: the
 * internal token proves the caller is our server, and the session token identifies the person.
 */
public interface AuthenticateDashboardUseCase {

    /** Compares in constant time with the configured token. */
    boolean isInternalTokenValid(String internalToken);

    /** @return empty if the session does not exist, expired, was closed, or the user or company is inactive */
    Optional<DashboardSession> session(String sessionToken);
}
