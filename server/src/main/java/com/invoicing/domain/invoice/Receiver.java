package com.invoicing.domain.invoice;

import com.invoicing.domain.message.Message;
/**
 * Voucher receiver.
 *
 * @param vatConditionId CondicionIVAReceptorId from RG 5616. The tax authority publishes the current
 *     values in FEParamGetCondicionIvaReceptor and they may change, so the tax authority validates the code.
 */
public record Receiver(DocumentKind documentType, long documentNumber, int vatConditionId) {

    public Receiver {
        if (documentType == null) {
            throw new InvalidInvoiceException("receiver.documentType", Message.of("receiver.documentType.required"));
        }
        switch (documentType) {
            case CUIT, CUIL -> {
                if (!Cuit.isValid(documentNumber)) {
                    throw new InvalidInvoiceException("receiver.documentNumber",
                            Message.of("receiver.document.invalid", documentType, documentNumber));
                }
            }
            case DNI -> {
                if (documentNumber < 1 || documentNumber > 99_999_999) {
                    throw new InvalidInvoiceException("receiver.documentNumber", Message.of("receiver.dni.invalid"));
                }
            }
            case FINAL_CONSUMER -> {
                if (documentNumber != 0) {
                    throw new InvalidInvoiceException("receiver.documentNumber",
                            Message.of("receiver.finalConsumer.number"));
                }
            }
        }
        if (vatConditionId <= 0) {
            throw new InvalidInvoiceException("receiver.vatConditionId",
                    Message.of("receiver.vatCondition.required"));
        }
    }
}
