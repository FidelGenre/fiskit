package com.invoicing.application.usecase;

import com.invoicing.application.port.in.InvalidCredentialsException;
import com.invoicing.application.port.in.AccountLockedException;
import com.invoicing.application.port.out.PasswordHasherPort;
import com.invoicing.application.port.out.UserRepository.LoginUser;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Email and password check with brute-force lockout. Used by both the company and admin logins, so
 * both are protected the same way.
 */
final class LoginGuard {

    /** Consecutive failed attempts before locking. */
    static final int MAX_FAILURES = 5;
    static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private final PasswordHasherPort hash;
    private final Clock clock;
    /**
     * Hash of a password nobody knows. Unknown emails are checked against it so the response time does
     * not reveal which emails are registered.
     */
    private final String hashFake;

    LoginGuard(PasswordHasherPort hash, Clock clock) {
        this.hash = hash;
        this.clock = clock;
        this.hashFake = hash.hash(RandomTokens.next(""));
    }

    /**
     * @param found the email's account, if any
     * @param failures records a failed attempt (and locks on reaching the maximum)
     * @return the account id if the password is correct and the account is active
     * @throws InvalidCredentialsException if it does not match or the account is inactive (it does not say which)
     * @throws AccountLockedException while the lock lasts
     */
    UUID verify(Optional<LoginUser> found, String password, FailureRecord failures) {
        String key = password == null ? "" : password;
        if (found.isEmpty()) {
            hash.matches(key, hashFake);
            throw new InvalidCredentialsException();
        }
        LoginUser account = found.get();
        Instant now = clock.instant();
        // While locked the password is not checked, so guessing cannot continue
        if (account.lockedUntil() != null && account.lockedUntil().isAfter(now)) {
            throw new AccountLockedException(Duration.between(now, account.lockedUntil()));
        }
        if (!hash.matches(key, account.passwordHash())) {
            failures.register(account.id(), MAX_FAILURES, now.plus(LOCK_DURATION));
            throw new InvalidCredentialsException();
        }
        if (!account.active()) {
            throw new InvalidCredentialsException();
        }
        return account.id();
    }

    @FunctionalInterface
    interface FailureRecord {
        void register(UUID id, int maxFailures, Instant lockUntil);
    }
}
