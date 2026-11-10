package com.invoicing.application.usecase;

import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.LookupTaxpayerUseCase;
import com.invoicing.application.port.in.TaxpayerLookupUnavailableException;
import com.invoicing.application.port.out.AuthorityAuthenticationException;
import com.invoicing.application.port.out.AuthorityAuthenticationPort;
import com.invoicing.application.port.out.AuthorityInvoicingException;
import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.application.port.out.TaxpayerRegistryPort;
import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.domain.certificate.AuthorityService;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.Cuit;
import com.invoicing.domain.invoice.Taxpayer;
import com.invoicing.domain.message.Message;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Looks up CUITs in the production registry with the platform's own credential, so companies do not need
 * to authorize anything. Answers are kept for a day: registry data rarely changes and the service is slow.
 */
public class LookupTaxpayerService implements LookupTaxpayerUseCase {

    static final Duration CACHE_FOR = Duration.ofHours(24);
    private static final int CACHE_LIMIT = 10_000;

    private final CredentialPort credentials;
    private final AuthorityAuthenticationPort authentication;
    private final TaxpayerRegistryPort registry;
    private final Clock clock;
    private final Map<Long, Cached> cache = new ConcurrentHashMap<>();

    public LookupTaxpayerService(CredentialPort credentials, AuthorityAuthenticationPort authentication,
            TaxpayerRegistryPort registry, Clock clock) {
        this.credentials = credentials;
        this.authentication = authentication;
        this.registry = registry;
        this.clock = clock;
    }

    @Override
    public Optional<Taxpayer> find(long cuit) {
        if (!Cuit.isValid(cuit)) {
            throw new InvalidDataException("cuit", Message.of("cuit.invalid"));
        }
        Instant now = clock.instant();
        Cached cached = cache.get(cuit);
        if (cached != null && now.isBefore(cached.until())) {
            return cached.taxpayer();
        }
        DecryptedCredential platform = credentials.platformCredential(Environment.LIVE)
                .orElseThrow(() -> new TaxpayerLookupUnavailableException(null));
        Optional<Taxpayer> found;
        try {
            AccessTicket ticket = authentication.getTicket(platform, AuthorityService.TAXPAYER_REGISTRY);
            found = registry.find(ticket, platform, cuit);
        } catch (AuthorityAuthenticationException | AuthorityInvoicingException e) {
            throw new TaxpayerLookupUnavailableException(e);
        }
        if (cache.size() >= CACHE_LIMIT) {
            cache.clear();
        }
        cache.put(cuit, new Cached(found, now.plus(CACHE_FOR)));
        return found;
    }

    private record Cached(Optional<Taxpayer> taxpayer, Instant until) {
    }
}
