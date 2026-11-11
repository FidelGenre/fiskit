package com.invoicing.application.port.in;

import java.util.Locale;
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
     * @param locale browser language, stored as the language of the account emails
     */
    StartedSession startSession(String email, String password, Locale locale);

    /** Idempotent: closing a missing or already closed session does not fail. */
    void closeSession(String sessionToken);

    Profile profile(DashboardSession session);

    /** @throws EmailNotVerifiedException if the person has not verified their email yet */
    void requireEmailVerified(DashboardSession session);

    /** @throws InvalidDataException if a name is missing or too long */
    Profile updateProfile(DashboardSession session, String name, String company);

    /**
     * Changes the password and closes every session of the person, this one included: they sign in again
     * with the new one.
     *
     * @throws InvalidCredentialsException if the current password is wrong
     * @throws InvalidDataException if the new one is too short or too long
     */
    void changePassword(DashboardSession session, String currentPassword, String newPassword);

    /** @param locale language of the account emails */
    record RegisterAccountCommand(String company, String name, String email, String password, Locale locale) {

        /** Never prints the password. */
        @Override
        public String toString() {
            return "RegisterAccountCommand[company=" + company + ", email=" + email + "]";
        }
    }

    /** @param locale language of the account emails: the browser language at sign-up or at the last login */
    record Profile(UUID userId, String name, String email, UUID tenantId, String company,
            boolean emailVerified, Locale locale) {
    }

    /** @param token returned only once; only its hash is stored */
    record StartedSession(String token, Instant expires, Profile profile) {
    }
}
