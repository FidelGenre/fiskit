package com.invoicing.domain.invoice;

/**
 * Receptor del comprobante.
 *
 * @param condicionIvaId CondicionIVAReceptorId de la RG 5616. Los valores vigentes los publica
 *     la autoridad fiscal en FEParamGetCondicionIvaReceptor y pueden cambiar, por eso la autoridad fiscal valida el código.
 */
public record Receiver(DocumentKind documentType, long documentNumber, int vatConditionId) {

    public Receiver {
        if (documentType == null) {
            throw new InvalidInvoiceException("receiver.documentType", "El tipo de documento es obligatorio");
        }
        switch (documentType) {
            case CUIT, CUIL -> {
                if (!Cuit.isValid(documentNumber)) {
                    throw new InvalidInvoiceException("receiver.documentNumber",
                            "El " + documentType + " del receptor no es válido: " + documentNumber);
                }
            }
            case DNI -> {
                if (documentNumber < 1 || documentNumber > 99_999_999) {
                    throw new InvalidInvoiceException("receiver.documentNumber", "El DNI del receptor no es válido");
                }
            }
            case FINAL_CONSUMER -> {
                if (documentNumber != 0) {
                    throw new InvalidInvoiceException("receiver.documentNumber",
                            "Para consumidor final sin identificar el número de documento debe ser 0");
                }
            }
        }
        if (vatConditionId <= 0) {
            throw new InvalidInvoiceException("receiver.vatConditionId",
                    "La condición frente al IVA del receptor es obligatoria (CondicionIVAReceptorId)");
        }
    }
}
