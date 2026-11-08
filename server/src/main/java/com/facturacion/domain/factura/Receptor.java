package com.facturacion.domain.factura;

/**
 * Receptor del comprobante.
 *
 * @param condicionIvaId CondicionIVAReceptorId de la RG 5616. Los valores vigentes los publica
 *     la autoridad fiscal en FEParamGetCondicionIvaReceptor y pueden cambiar, por eso la autoridad fiscal valida el código.
 */
public record Receptor(TipoDocumento tipoDocumento, long numeroDocumento, int condicionIvaId) {

    public Receptor {
        if (tipoDocumento == null) {
            throw new FacturaInvalidaException("receptor.tipoDocumento", "El tipo de documento es obligatorio");
        }
        switch (tipoDocumento) {
            case CUIT, CUIL -> {
                if (!Cuit.esValido(numeroDocumento)) {
                    throw new FacturaInvalidaException("receptor.numeroDocumento",
                            "El " + tipoDocumento + " del receptor no es válido: " + numeroDocumento);
                }
            }
            case DNI -> {
                if (numeroDocumento < 1 || numeroDocumento > 99_999_999) {
                    throw new FacturaInvalidaException("receptor.numeroDocumento", "El DNI del receptor no es válido");
                }
            }
            case CONSUMIDOR_FINAL -> {
                if (numeroDocumento != 0) {
                    throw new FacturaInvalidaException("receptor.numeroDocumento",
                            "Para consumidor final sin identificar el número de documento debe ser 0");
                }
            }
        }
        if (condicionIvaId <= 0) {
            throw new FacturaInvalidaException("receptor.condicionIvaId",
                    "La condición frente al IVA del receptor es obligatoria (CondicionIVAReceptorId)");
        }
    }
}
