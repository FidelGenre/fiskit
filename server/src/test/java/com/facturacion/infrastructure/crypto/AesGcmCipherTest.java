package com.facturacion.infrastructure.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.facturacion.infrastructure.crypto.AesGcmCipher.CifradoException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class AesGcmCipherTest {

    private static final byte[] CLAVE = new byte[32];
    private static final byte[] CONTEXTO = "fila-1".getBytes(StandardCharsets.UTF_8);
    private static final byte[] TEXTO = "secreto".getBytes(StandardCharsets.UTF_8);

    private final AesGcmCipher cipher = new AesGcmCipher();

    @Test
    void cifraConElFormatoDocumentadoYDescifra() {
        byte[] cifrado = cipher.cifrar(TEXTO, CLAVE, CONTEXTO);

        assertThat(cifrado).hasSize(12 + TEXTO.length + 16);
        assertThat(cipher.descifrar(cifrado, CLAVE, CONTEXTO)).isEqualTo(TEXTO);
    }

    @Test
    void usaUnNonceDistintoEnCadaCifrado() {
        assertThat(cipher.cifrar(TEXTO, CLAVE, CONTEXTO)).isNotEqualTo(cipher.cifrar(TEXTO, CLAVE, CONTEXTO));
    }

    @Test
    void fallaSiElDatoSeCopiaAOtroContexto() {
        byte[] cifrado = cipher.cifrar(TEXTO, CLAVE, CONTEXTO);

        assertThatThrownBy(() -> cipher.descifrar(cifrado, CLAVE, "fila-2".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(CifradoException.class);
    }

    @Test
    void fallaSiElDatoFueAlterado() {
        byte[] cifrado = cipher.cifrar(TEXTO, CLAVE, CONTEXTO);
        cifrado[cifrado.length - 1] ^= 1;

        assertThatThrownBy(() -> cipher.descifrar(cifrado, CLAVE, CONTEXTO)).isInstanceOf(CifradoException.class);
    }

    @Test
    void rechazaClavesQueNoSonDe256Bits() {
        assertThatThrownBy(() -> cipher.cifrar(TEXTO, new byte[16], CONTEXTO)).isInstanceOf(CifradoException.class);
    }
}
