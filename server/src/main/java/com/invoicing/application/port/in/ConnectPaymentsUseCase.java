package com.invoicing.application.port.in;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.out.PaymentConnectionRepository.Settings;
import com.invoicing.domain.certificate.Environment;
import java.time.Instant;
import java.util.Optional;

/**
 * A company connects its Mercado Pago account and every approved payment it receives is invoiced on its
 * own, without code; refunds get their credit note.
 */
public interface ConnectPaymentsUseCase {

    /** False when the platform's OAuth application is not configured. */
    boolean available();

    /** Where to send the person to authorize; the invoices will go to {@code environment}. */
    String authorizationUrl(DashboardSession session, Environment environment);

    /**
     * Finishes the authorization with the code and state of the redirect.
     *
     * @throws InvalidDataException if the state is not valid, expired or belongs to another company
     */
    Status connect(DashboardSession session, String code, String state);

    Optional<Status> status(DashboardSession session);

    /** @throws ResourceNotFoundException if nothing is connected */
    Status updateSettings(DashboardSession session, Environment environment, Settings settings);

    void disconnect(DashboardSession session);

    /**
     * A notification from the provider: the payment is read back from the provider with the account's
     * token, so a forged notification cannot issue anything.
     */
    void handleNotification(String accountId, String paymentId);

    /**
     * Looks for new payments of every connected account: the provider only notifies payments made through
     * the platform, so links, QR or transfers made from the provider's own app are found this way.
     */
    void syncRecentPayments();

    record Status(String accountId, Environment environment, Settings settings, Instant connectedAt) {
    }
}
