package com.invoicing.application.port.out;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Mutual exclusion across all instances. The tax authority numbers sequentially per CUIT, point of sale
 * and type, so only one issue per key can be in progress.
 */
public interface NumberingLockPort {

    /** @throws AuthorityInvoicingException with reason NUMBERING_BUSY if the lock is not obtained in time */
    <T> T runWithLock(UUID tenantId, String key, Supplier<T> action);
}
