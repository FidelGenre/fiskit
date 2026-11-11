package com.invoicing.application.port.out;

import com.invoicing.application.port.out.SellerPaymentsPort.Item;
import com.invoicing.application.port.out.SellerPaymentsPort.Tokens;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** An online store platform (Tiendanube) seen from the companies that install the platform's app. */
public interface StoreOrdersPort {

    /** False when the platform's app is not configured. */
    boolean available();

    /** Where to send the company to install the app; it comes back with a code and this state. */
    String installUrl(String state);

    /** Exchanges the code of the redirect for the store's token (it does not expire). */
    Tokens exchange(String code);

    /** Asks the store to notify the platform of order changes and of the app being uninstalled. */
    void subscribe(String accessToken, String storeId);

    /** The order as the store has it; empty if it does not exist for that store. */
    Optional<StoreOrder> order(String accessToken, String storeId, String orderId);

    /** The store's orders updated in the last {@code hours}, with that payment status (paid, refunded...). */
    List<StoreOrder> recentOrders(String accessToken, String storeId, String paymentStatus, int hours);

    /** Whether the body was signed by the store platform with the app's secret. */
    boolean validSignature(byte[] body, String signature);

    /**
     * @param paymentStatus paid, refunded, voided, pending...
     * @param documentType the buyer's document as the store gives it: dni, cuit or cuil; null if unknown
     */
    record StoreOrder(
            String id,
            String number,
            String paymentStatus,
            BigDecimal total,
            String currency,
            String documentType,
            String documentNumber,
            String email,
            String name,
            List<Item> items,
            Instant paidAt,
            boolean cancelled) {

        public StoreOrder(String id, String number, String paymentStatus, BigDecimal total, String currency,
                String documentType, String documentNumber, String email, String name, List<Item> items,
                Instant paidAt) {
            this(id, number, paymentStatus, total, currency, documentType, documentNumber, email, name, items, paidAt,
                    false);
        }

        /** Paid and still standing: a cancelled sale is never invoiced. */
        public boolean paid() {
            return "paid".equals(paymentStatus) && !cancelled;
        }

        /**
         * Refunded, voided or cancelled: the sale is undone. Cancelling keeps the payment as paid (the store
         * gives the money back on its own), but the sale no longer happened.
         */
        public boolean undone() {
            return cancelled || "refunded".equals(paymentStatus) || "voided".equals(paymentStatus);
        }
    }
}
