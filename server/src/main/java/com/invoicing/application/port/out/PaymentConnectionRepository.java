package com.invoicing.application.port.out;

import com.invoicing.application.port.out.SellerPaymentsPort.Tokens;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.InvoiceConcept;
import com.invoicing.domain.invoice.VatRateKind;
import com.invoicing.domain.invoice.VoucherKind;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Companies' connected payment accounts, with their tokens encrypted at rest. */
public interface PaymentConnectionRepository {

    /** Connects the account, or replaces its tokens if it was already connected; keeps the settings. */
    void save(UUID tenantId, Environment environment, Tokens tokens);

    Optional<Connection> find(UUID tenantId);

    /** The company that connected that provider account, with its tokens decrypted. */
    Optional<Connection> findByAccount(String accountId);

    void updateTokens(UUID tenantId, Tokens tokens);

    /** Every connection with automatic invoicing on, across companies. */
    java.util.List<Connection> enabled();

    void updateSettings(UUID tenantId, Environment environment, Settings settings);

    void delete(UUID tenantId);

    /** @param environment where the invoices of its payments are issued */
    record Connection(UUID tenantId, String accountId, Environment environment, Tokens tokens, Settings settings,
            Instant connectedAt) {
    }

    /**
     * @param type INVOICE_C (monotributo) or INVOICE_B
     * @param vatRate for INVOICE_B: the VAT included in the price
     */
    /** @param skipTransfers transfers between people are not invoiced, only sales */
    record Settings(VoucherKind type, VatRateKind vatRate, InvoiceConcept concept, boolean enabled,
            boolean skipTransfers) {

        public static final Settings DEFAULT = new Settings(VoucherKind.INVOICE_C, null, InvoiceConcept.PRODUCTS, true,
                true);
    }
}
