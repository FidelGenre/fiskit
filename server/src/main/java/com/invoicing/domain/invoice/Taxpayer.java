package com.invoicing.domain.invoice;

/**
 * A taxpayer as the tax authority's registry knows it, to fill in the receiver of an invoice.
 *
 * @param legal true for a company, false for a person
 * @param active the CUIT is active
 * @param address fiscal address; null if the registry does not have it
 * @param monotributoCategory for example "H"; null if not a monotributista
 */
public record Taxpayer(
        long cuit,
        String name,
        boolean legal,
        boolean active,
        VatCondition vatCondition,
        Address address,
        String monotributoCategory) {

    /** VAT condition, with the receiver code (RG 5616) to use when invoicing them. */
    public enum VatCondition {
        REGISTERED(1),
        EXEMPT(4),
        NOT_REGISTERED(5),
        MONOTRIBUTO(6);

        private final int receiverConditionId;

        VatCondition(int receiverConditionId) {
            this.receiverConditionId = receiverConditionId;
        }

        public int receiverConditionId() {
            return receiverConditionId;
        }
    }

    public record Address(String street, String city, String province, String postalCode) {
    }
}
