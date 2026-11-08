package com.invoicing.application.port.out;

import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.AuthorityMessage;
import com.invoicing.domain.invoice.VoucherKind;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * The tax authority's electronic invoicing (WSFEv1). Every operation fails with {@link AuthorityInvoicingException}.
 */
public interface AuthorityInvoicingPort {

    /** Last authorized number for the point of sale and type; 0 if there is none yet. */
    long lastAuthorized(AccessTicket ticket, DecryptedCredential credential, int pointOfSale, VoucherKind type);

    /**
     * Requests the CAE for a voucher. A tax authority rejection comes back as a non-approved response; the
     * exception with reason UNCERTAIN_RESULT means the tax authority may have authorized it.
     */
    CaeResponse requestCae(
            AccessTicket ticket, DecryptedCredential credential, InvoiceData data, long number);

    /** Authorized voucher with that number, or empty if the tax authority has no record of it. */
    Optional<RegisteredVoucher> query(
            AccessTicket ticket, DecryptedCredential credential, int pointOfSale, VoucherKind type, long number);

    /** Points of sale the company registered for web services. In testing the list is usually empty. */
    List<AuthorityPointOfSale> pointsOfSale(AccessTicket ticket, DecryptedCredential credential);

    /**
     * @param emissionType for example CAE or CAEA
     * @param dropped drop date, or null if still active
     */
    record AuthorityPointOfSale(int number, String emissionType, boolean blocked, LocalDate dropped) {

        public boolean enabled() {
            return !blocked && dropped == null;
        }
    }

    record CaeResponse(
            boolean approved,
            String cae,
            LocalDate caeDueDate,
            List<AuthorityMessage> observations,
            List<AuthorityMessage> errors) {

        public CaeResponse {
            observations = List.copyOf(observations);
            errors = List.copyOf(errors);
        }
    }

    record RegisteredVoucher(
            long number,
            int documentType,
            long documentNumber,
            LocalDate date,
            BigDecimal total,
            String cae,
            LocalDate caeDueDate) {
    }
}
