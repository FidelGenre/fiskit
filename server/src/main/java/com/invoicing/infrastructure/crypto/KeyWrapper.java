package com.invoicing.infrastructure.crypto;

/**
 * Envuelve y desenvuelve claves de datos (DEK) con una clave maestra (KEK). Es el punto donde se
 * conecta un KMS (AWS KMS, Google Cloud KMS, Vault) sin tocar el resto del código.
 */
public interface KeyWrapper {

    WrappedDek wrap(byte[] dek);

    byte[] unwrap(byte[] wrappedDek, String kekId);

    record WrappedDek(byte[] value, String kekId) {
    }
}
