package com.invoicing.infrastructure.crypto;

/**
 * Wraps and unwraps data keys (DEK) with a master key (KEK). This is where a KMS (AWS KMS, Google
 * Cloud KMS, Vault) plugs in without touching the rest of the code.
 */
public interface KeyWrapper {

    WrappedDek wrap(byte[] dek);

    byte[] unwrap(byte[] wrappedDek, String kekId);

    record WrappedDek(byte[] value, String kekId) {
    }
}
