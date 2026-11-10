package com.invoicing.domain.invoice;

import java.time.LocalDate;

/**
 * The issuer's data printed on its vouchers, as registered with the tax authority.
 *
 * @param tradeName optional, shown above the legal name
 * @param grossIncome gross income tax registration ("Ingresos Brutos"), optional
 * @param activityStart start of activities, optional
 */
public record IssuerProfile(
        String legalName,
        String tradeName,
        String address,
        VatCondition vatCondition,
        String grossIncome,
        LocalDate activityStart) {

    public enum VatCondition {
        MONOTRIBUTO("Responsable Monotributo"),
        REGISTERED("IVA Responsable Inscripto"),
        EXEMPT("IVA Sujeto Exento");

        private final String label;

        VatCondition(String label) {
            this.label = label;
        }

        /** As the tax authority names it on the voucher. */
        public String label() {
            return label;
        }

        /** The most likely one for someone issuing that type of voucher, when there is no profile yet. */
        public static VatCondition guessFor(VoucherKind type) {
            return type.itemizesVat() ? REGISTERED : MONOTRIBUTO;
        }
    }
}
