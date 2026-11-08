package com.invoicing.domain.invoice;

/** Reglas del CUIT/CUIL: 11 dígitos con dígito verificador módulo 11. */
public final class Cuit {

    private static final int[] PESOS = {5, 4, 3, 2, 7, 6, 5, 4, 3, 2};

    private Cuit() {
    }

    public static boolean isValid(long cuit) {
        if (cuit < 10_000_000_000L || cuit > 99_999_999_999L) {
            return false;
        }
        String digits = Long.toString(cuit);
        int sum = 0;
        for (int i = 0; i < PESOS.length; i++) {
            sum += (digits.charAt(i) - '0') * PESOS[i];
        }
        int check = 11 - (sum % 11);
        if (check == 11) {
            check = 0;
        }
        // Un resultado de 10 no es un dígito: ese número no puede ser un CUIT
        return check != 10 && check == digits.charAt(10) - '0';
    }
}
