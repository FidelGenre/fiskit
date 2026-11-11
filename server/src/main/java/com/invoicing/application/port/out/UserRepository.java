package com.invoicing.application.port.out;

import java.util.Locale;
import com.invoicing.application.port.in.ManageAccountUseCase.Profile;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Dashboard users. */
public interface UserRepository {

    /**
     * Creates the company and its owner user in a single transaction.
     *
     * @param email already normalized (trimmed and lowercase)
     * @throws EmailAlreadyRegisteredException if the email already exists
     */
    Profile registerCompany(String company, String name, String email, String passwordHash, Locale locale);

    Optional<LoginUser> findForLogin(String email);

    /**
     * Adds one failed attempt. On reaching {@code maxFailures} it locks the account until
     * {@code lockUntil} and resets the counter. It is atomic: two simultaneous attempts count as two.
     */
    void registerFailure(UUID userId, int maxFailures, Instant lockUntil);

    /** Resets the failed attempts and stores the login date. */
    /** Resets the failed attempts and stores the language of the browser used to log in. */
    void registerLogin(UUID userId, Locale locale);

    Optional<Profile> profile(UUID userId);

    /** @param email already normalized. @return empty if it does not exist or the user or company is inactive */
    Optional<Profile> activeProfileByEmail(String email);

    /** Active users of an active company, to send them account notices. */
    List<Profile> activeProfilesOfCompany(UUID tenantId);

    void markEmailVerified(UUID userId);

    /** Changes the password and clears the failed-attempt lock. */
    void changePassword(UUID userId, String passwordHash);

    /** The person's name and their company's name. */
    void updateNames(UUID userId, UUID tenantId, String name, String company);

    /** @param active the user and their company are active */
    record LoginUser(UUID id, String passwordHash, boolean active, Instant lockedUntil) {

        @Override
        public String toString() {
            return "LoginUser[id=" + id + ", active=" + active + "]";
        }
    }
}
