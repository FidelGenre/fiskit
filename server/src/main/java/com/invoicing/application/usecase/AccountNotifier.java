package com.invoicing.application.usecase;

import com.invoicing.application.port.in.ManageAccountUseCase.Profile;
import com.invoicing.application.port.out.EmailOutboxPort;
import com.invoicing.application.port.out.EmailTokenRepository;
import com.invoicing.application.port.out.EmailTokenRepository.Purpose;
import java.time.Clock;
import java.time.Duration;

/**
 * Crea los enlaces de un solo uso y encola los emails de la cuenta.
 *
 * <p>Creates single-use links and enqueues account emails.
 */
public class AccountNotifier {

    static final Duration VERIFICATION_VALIDITY = Duration.ofHours(48);
    static final Duration RESET_VALIDITY = Duration.ofHours(1);
    private static final String VERIFICATION_PREFIX = "vfy_";
    private static final String RESET_PREFIX = "rst_";

    private final EmailTokenRepository tokens;
    private final EmailOutboxPort outbox;
    private final EmailTemplates templates;
    private final Clock clock;

    public AccountNotifier(EmailTokenRepository tokens, EmailOutboxPort outbox, EmailTemplates templates,
            Clock clock) {
        this.tokens = tokens;
        this.outbox = outbox;
        this.templates = templates;
        this.clock = clock;
    }

    void sendVerification(Profile profile) {
        String token = RandomTokens.next(VERIFICATION_PREFIX);
        tokens.create(profile.userId(), Purpose.VERIFY_EMAIL, AuthenticateApiKeyService.sha256(token),
                clock.instant().plus(VERIFICATION_VALIDITY));
        outbox.enqueue(templates.verification(profile.email(), profile.name(), token));
    }

    void sendReset(Profile profile) {
        String token = RandomTokens.next(RESET_PREFIX);
        tokens.create(profile.userId(), Purpose.RESET_PASSWORD, AuthenticateApiKeyService.sha256(token),
                clock.instant().plus(RESET_VALIDITY));
        outbox.enqueue(templates.reset(profile.email(), profile.name(), token));
    }

    void notifyPasswordChanged(Profile profile) {
        outbox.enqueue(templates.passwordChanged(profile.email(), profile.name()));
    }
}
