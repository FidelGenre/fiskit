package com.facturacion.domain.factura;

/** Reglas del CUIT/CUIL: 11 dígitos con dígito verificador módulo 11. */
public final class Cuit {

    private static final int[] PESOS = {5, 4, 3, 2, 7, 6, 5, 4, 3, 2};

    private Cuit() {
    }

    public static boolean esValido(long cuit) {
        if (cuit < 10_000_000_000L || cuit > 99_999_999_999L) {
            return false;
        }
        String digitos = Long.toString(cuit);
        int suma = 0;
        for (int i = 0; i < PESOS.length; i++) {
            suma += (digitos.charAt(i) - '0') * PESOS[i];
        }
        int verificador = 11 - (suma % 11);
        if (verificador == 11) {
            verificador = 0;
        }
        // Un resultado de 10 no es un dígito: ese número no puede ser un CUIT
        return verificador != 10 && verificador == digitos.charAt(10) - '0';
    }
}
