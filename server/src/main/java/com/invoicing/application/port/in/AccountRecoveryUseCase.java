package com.invoicing.application.port.in;

import com.invoicing.application.command.DashboardSession;

/** Email verification and password reset, with single-use links sent by email. */
public interface AccountRecoveryUseCase {

    /** @throws InvalidTokenException if the link does not exist, was already used or expired */
    void verifyEmail(String token);

    /** Sends another verification link. Does nothing if the email is already verified. */
    void resendVerification(DashboardSession session);

    /**
     * Sends a link to choose a new password. If the email has no account it does nothing and does not
     * fail: the response does not reveal which emails are registered.
     */
    void requestReset(String email);

    /**
     * Changes the password, closes every open session and notifies by email.
     *
     * @throws InvalidDataException if the new password is not valid (the link stays usable)
     * @throws InvalidTokenException if the link does not exist, was already used or expired
     */
    void resetPassword(String token, String newPassword);
}
