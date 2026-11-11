package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.port.out.StoreConnectionRepository;
import com.invoicing.infrastructure.crypto.AesGcmCipher;
import com.invoicing.infrastructure.crypto.KeyWrapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The Tiendanube rows of payment_connections, with the same per-row encryption as Mercado Pago. */
@Repository
public class StoreConnectionJdbcRepository extends PaymentConnectionJdbcRepository implements StoreConnectionRepository {

    public StoreConnectionJdbcRepository(JdbcClient jdbc, KeyWrapper keys, AesGcmCipher cipher) {
        super(jdbc, keys, cipher, "TIENDANUBE");
    }
}
