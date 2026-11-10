package com.invoicing.application.port.out;

import com.invoicing.domain.invoice.IssuerProfile;
import java.util.Optional;
import java.util.UUID;

/** The issuer's data printed on the vouchers, one per company. */
public interface IssuerProfileRepository {

    Optional<IssuerProfile> find(UUID tenantId);

    void save(UUID tenantId, IssuerProfile profile);

    /** The company's contact email, where its customers' replies go. */
    Optional<String> contactEmail(UUID tenantId);
}
