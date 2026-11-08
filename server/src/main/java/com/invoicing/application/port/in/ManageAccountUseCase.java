package com.invoicing.application.port.in;

import com.invoicing.application.command.DashboardSession;
import java.time.Instant;
import java.util.UUID;

/** Company sign-up, dashboard login and logout. */
public interface ManageAccountUseCase {

    /**
     * Creates the company with its first user (owner) and opens a session.
     *
     * @throws InvalidDataException if any value is not valid
     * @throws com.invoicing.application.port.out.EmailAlreadyRegisteredException if the email already has an account
     */
    StartedSession register(RegisterAccountCommand command);

    /**
     * @throws InvalidCredentialsException if the email or password do not match (it does not say which)
     * @throws AccountLockedException after too many consecutive failed attempts
     */
    StartedSession startSession(String email, String password);

    /** Idempotent: closing a missing or already closed session does not fail. */
    void closeSession(String sessionToken);

    Profile profile(DashboardSession session);

    /** @throws EmailNotVerifiedException if the person has not verified their email yet */
    void requireEmailVerified(DashboardSession session);

    record RegisterAccountCommand(String company, String name, String email, String password) {

        /** Never prints the password. */
        @Override
        public String toString() {
            return "RegistrarCuentaCommand[empresa=" + company + ", email=" + email + "]";
        }
    }

    record Profile(UUID userId, String name, String email, UUID tenantId, String company,
            boolean emailVerified) {
    }

    /** @param token returned only once; only its hash is stored */
    record StartedSession(String token, Instant expires, Profile profile) {
    }
}
