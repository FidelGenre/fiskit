package com.facturacion.infrastructure.crypto;

/**
 * Envuelve y desenvuelve claves de datos (DEK) con una clave maestra (KEK). Es el punto donde se
 * conecta un KMS (AWS KMS, Google Cloud KMS, Vault) sin tocar el resto del código.
 */
public interface KeyWrapper {

    DekEnvuelta envolver(byte[] dek);

    byte[] desenvolver(byte[] dekEnvuelta, String kekId);

    record DekEnvuelta(byte[] valor, String kekId) {
    }
}
