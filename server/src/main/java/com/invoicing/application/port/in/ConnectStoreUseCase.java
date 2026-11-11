package com.invoicing.application.port.in;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.ConnectPaymentsUseCase.Status;
import com.invoicing.application.port.out.PaymentConnectionRepository.Settings;
import com.invoicing.domain.certificate.Environment;
import java.util.Optional;

/**
 * A company installs the platform's app in its online store (Tiendanube) and every paid order is invoiced
 * on its own; refunded or voided orders get their credit note.
 */
public interface ConnectStoreUseCase {

    /** False when the platform's app is not configured. */
    boolean available();

    /** Where to send the person to install the app; the invoices will go to {@code environment}. */
    String installUrl(DashboardSession session, Environment environment);

    /**
     * Finishes the installation with the code of the redirect. With the state of {@link #installUrl}, the
     * environment comes from it; without one (installed from the store's app market), invoices go to the
     * test environment until the company changes it, and the dashboard asks the person to confirm first.
     *
     * @throws InvalidDataException if the state is not valid or the store belongs to another company
     */
    Status connect(DashboardSession session, String code, String state);

    Optional<Status> status(DashboardSession session);

    /** @throws ResourceNotFoundException if nothing is connected */
    Status updateSettings(DashboardSession session, Environment environment, Settings settings);

    void disconnect(DashboardSession session);

    /** An order changed: it is read back from the store with its token, so a forged call issues nothing. */
    void handleOrder(String storeId, String orderId);

    /** Whether a notification body was signed by the store platform with the app secret. */
    boolean authentic(byte[] body, String signature);

    /** The app was uninstalled, or the store asked to delete its data: the connection is removed. */
    void forget(String storeId);

    /** Looks for paid and undone orders the notifications may have missed, in every connected store. */
    void syncRecentOrders();
}
