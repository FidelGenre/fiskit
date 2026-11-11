package com.invoicing.application.port.out;

/**
 * Companies' connected online stores (Tiendanube), stored like payment accounts: one per company, with
 * the access token encrypted. The account id is the store id.
 */
public interface StoreConnectionRepository extends PaymentConnectionRepository {
}
