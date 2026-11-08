package com.invoicing.application.port.out;

import com.invoicing.application.command.AdminSession;
import com.invoicing.application.port.in.PlatformAdminUseCase.AdminProfile;
import com.invoicing.application.port.out.UserRepository.LoginUser;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Platform admins and their sessions. */
public interface AdminRepository {

    /** @param email already normalized */
    Optional<LoginUser> findForLogin(String email);

    /** Same as {@link UserRepository#registerFailure}. */
    void registerFailure(UUID adminId, int maxFailures, Instant lockUntil);

    void registerLogin(UUID adminId);

    Optional<AdminProfile> profile(UUID adminId);

    /** @return true if it was created; false if an admin with that email already existed (it is not modified) */
    boolean createIfMissing(String email, String name, String passwordHash);

    /** Also deletes the same admin's expired or closed sessions. */
    void createSession(UUID adminId, byte[] hashToken, Instant expires);

    /** @return empty if it does not exist, expired, was closed or the admin is disabled */
    Optional<AdminSession> findValidSession(byte[] hashToken, Instant now);

    void revokeSession(byte[] hashToken);
}
