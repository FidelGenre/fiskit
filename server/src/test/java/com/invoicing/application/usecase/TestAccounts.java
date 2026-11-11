package com.invoicing.application.usecase;

import java.util.Locale;
import com.invoicing.application.command.AdminSession;
import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.PlatformAdminUseCase.AdminAction;
import com.invoicing.application.port.in.PlatformAdminUseCase.AdminCompany;
import com.invoicing.application.port.in.PlatformAdminUseCase.CompanyStatus;
import com.invoicing.application.port.in.PlatformAdminUseCase.AdminProfile;
import com.invoicing.application.port.in.PlatformAdminUseCase.PlatformSummary;
import com.invoicing.application.port.in.ManageAccountUseCase.Profile;
import com.invoicing.application.port.out.AdminRepository;
import com.invoicing.application.port.out.EmailOutboxPort;
import com.invoicing.application.port.out.EmailAlreadyRegisteredException;
import com.invoicing.application.port.out.PasswordHasherPort;
import com.invoicing.application.port.out.PlatformRepository;
import com.invoicing.application.port.out.SessionRepository;
import com.invoicing.application.port.out.EmailTokenRepository;
import com.invoicing.application.port.out.UserRepository;
import com.invoicing.application.port.out.UserRepository.LoginUser;
import java.nio.ByteBuffer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** In-memory test doubles for account, recovery and admin tests. */
final class TestAccounts {

    private TestAccounts() {
    }

    /** Trivial, fast hash: the tests do not need Argon2. */
    static final class FakeHasher implements PasswordHasherPort {

        int verifications;

        @Override
        public String hash(String password) {
            return "hash:" + password;
        }

        @Override
        public boolean matches(String password, String hash) {
            verifications++;
            return hash.equals("hash:" + password);
        }
    }

    static final class User {
        final UUID id = UUID.randomUUID();
        final UUID tenantId = UUID.randomUUID();
        String company;
        String name;
        final String email;
        Locale locale;
        String hash;
        boolean active = true;
        boolean verified;
        int failures;
        Instant lockedUntil;

        User(String company, String name, String email, String hash, Locale locale) {
            this.locale = locale;
            this.company = company;
            this.name = name;
            this.email = email;
            this.hash = hash;
        }

        Profile profile() {
            return new Profile(id, name, email, tenantId, company, verified, locale);
        }

        LoginUser forLogin() {
            return new LoginUser(id, hash, active, lockedUntil);
        }

        void failure(int maxFailures, Instant lockUntil) {
            if (failures + 1 >= maxFailures) {
                failures = 0;
                lockedUntil = lockUntil;
            } else {
                failures++;
            }
        }
    }

    static final class InMemoryUsers implements UserRepository {

        @Override
        public void updateNames(UUID userId, UUID tenantId, String name, String company) {
            User user = byId(userId);
            user.name = name;
            user.company = company;
        }

        final Map<String, User> byEmail = new HashMap<>();

        @Override
        public Profile registerCompany(String company, String name, String email, String passwordHash, Locale locale) {
            if (byEmail.containsKey(email)) {
                throw new EmailAlreadyRegisteredException();
            }
            User user = new User(company, name, email, passwordHash, locale);
            byEmail.put(email, user);
            return user.profile();
        }

        @Override
        public Optional<LoginUser> findForLogin(String email) {
            return Optional.ofNullable(byEmail.get(email)).map(User::forLogin);
        }

        @Override
        public void registerFailure(UUID userId, int maxFailures, Instant lockUntil) {
            byId(userId).failure(maxFailures, lockUntil);
        }

        @Override
        public void registerLogin(UUID userId, Locale locale) {
            User u = byId(userId);
            u.locale = locale;
            u.failures = 0;
            u.lockedUntil = null;
        }

        @Override
        public Optional<Profile> profile(UUID userId) {
            return Optional.of(byId(userId).profile());
        }

        @Override
        public Optional<Profile> activeProfileByEmail(String email) {
            return Optional.ofNullable(byEmail.get(email)).filter(u -> u.active).map(User::profile);
        }

        @Override
        public List<Profile> activeProfilesOfCompany(UUID tenantId) {
            return byEmail.values().stream().filter(u -> u.active).map(User::profile)
                    .filter(p -> p.tenantId().equals(tenantId)).toList();
        }

        @Override
        public void markEmailVerified(UUID userId) {
            byId(userId).verified = true;
        }

        @Override
        public void changePassword(UUID userId, String passwordHash) {
            User u = byId(userId);
            u.hash = passwordHash;
            u.failures = 0;
            u.lockedUntil = null;
        }

        User byId(UUID id) {
            return byEmail.values().stream().filter(u -> u.id.equals(id)).findFirst().orElseThrow();
        }
    }

    static final class InMemorySessions implements SessionRepository {

        /** Token hash -> user. */
        final Map<ByteBuffer, UUID> valid = new HashMap<>();

        @Override
        public void create(UUID userId, byte[] hashToken, Instant expires) {
            valid.put(ByteBuffer.wrap(hashToken), userId);
        }

        @Override
        public Optional<DashboardSession> findValid(byte[] hashToken, Instant now) {
            return Optional.empty();
        }

        @Override
        public void revoke(byte[] hashToken) {
            valid.remove(ByteBuffer.wrap(hashToken));
        }

        @Override
        public void revokeAll(UUID userId) {
            valid.values().removeIf(userId::equals);
        }
    }

    static final class InMemoryTokens implements EmailTokenRepository {

        record Token(UUID userId, Purpose purpose, Instant expires) {
        }

        final Map<ByteBuffer, Token> tokens = new HashMap<>();

        @Override
        public void create(UUID userId, Purpose purpose, byte[] hashToken, Instant expires) {
            tokens.values().removeIf(t -> t.userId().equals(userId) && t.purpose() == purpose);
            tokens.put(ByteBuffer.wrap(hashToken), new Token(userId, purpose, expires));
        }

        @Override
        public Optional<UUID> consume(Purpose purpose, byte[] hashToken, Instant now) {
            Token token = tokens.get(ByteBuffer.wrap(hashToken));
            if (token == null || token.purpose() != purpose || !token.expires().isAfter(now)) {
                return Optional.empty();
            }
            tokens.remove(ByteBuffer.wrap(hashToken));
            return Optional.of(token.userId());
        }
    }

    static final class InMemoryOutbox implements EmailOutboxPort {

        private static final Pattern TOKEN = Pattern.compile("token=([A-Za-z0-9_-]+)");

        final List<Email> sent = new ArrayList<>();

        @Override
        public void enqueue(Email email) {
            sent.add(email);
        }

        Email last() {
            return sent.get(sent.size() - 1);
        }

        /** The link token from the last email, as the person would see it. */
        String lastToken() {
            Matcher m = TOKEN.matcher(last().text());
            if (!m.find()) {
                throw new AssertionError("The last email has no link with a token");
            }
            return m.group(1);
        }
    }

    static final class InMemoryAdmins implements AdminRepository {

        static final class Admin {
            final UUID id = UUID.randomUUID();
            final String email;
            final String name;
            final String hash;
            boolean active = true;
            int failures;
            Instant lockedUntil;

            Admin(String email, String name, String hash) {
                this.email = email;
                this.name = name;
                this.hash = hash;
            }
        }

        final Map<String, Admin> byEmail = new HashMap<>();
        final Map<ByteBuffer, UUID> sessions = new HashMap<>();

        @Override
        public Optional<LoginUser> findForLogin(String email) {
            return Optional.ofNullable(byEmail.get(email))
                    .map(a -> new LoginUser(a.id, a.hash, a.active, a.lockedUntil));
        }

        @Override
        public void registerFailure(UUID adminId, int maxFailures, Instant lockUntil) {
            Admin a = byId(adminId);
            if (a.failures + 1 >= maxFailures) {
                a.failures = 0;
                a.lockedUntil = lockUntil;
            } else {
                a.failures++;
            }
        }

        @Override
        public void registerLogin(UUID adminId) {
            byId(adminId).failures = 0;
        }

        @Override
        public Optional<AdminProfile> profile(UUID adminId) {
            Admin a = byId(adminId);
            return Optional.of(new AdminProfile(a.id, a.name, a.email));
        }

        @Override
        public boolean createIfMissing(String email, String name, String passwordHash) {
            return byEmail.putIfAbsent(email, new Admin(email, name, passwordHash)) == null;
        }

        @Override
        public void createSession(UUID adminId, byte[] hashToken, Instant expires) {
            sessions.put(ByteBuffer.wrap(hashToken), adminId);
        }

        @Override
        public Optional<AdminSession> findValidSession(byte[] hashToken, Instant now) {
            return Optional.ofNullable(sessions.get(ByteBuffer.wrap(hashToken))).map(AdminSession::new);
        }

        @Override
        public void revokeSession(byte[] hashToken) {
            sessions.remove(ByteBuffer.wrap(hashToken));
        }

        Admin byId(UUID id) {
            return byEmail.values().stream().filter(a -> a.id.equals(id)).findFirst().orElseThrow();
        }
    }

    static final class InMemoryPlatform implements PlatformRepository {

        record Action(UUID admin, String action, UUID company, String detail) {
        }

        final Map<UUID, CompanyStatus> companies = new HashMap<>();
        final List<Action> actions = new ArrayList<>();
        final Map<UUID, com.invoicing.domain.billing.Subscription> plans = new HashMap<>();
        String lastSearch;
        Instant lastFrom;

        UUID addCompany() {
            UUID id = UUID.randomUUID();
            companies.put(id, CompanyStatus.ACTIVE);
            return id;
        }

        @Override
        public PlatformSummary summary(Instant from) {
            lastFrom = from;
            long active = companies.values().stream().filter(e -> e == CompanyStatus.ACTIVE).count();
            return new PlatformSummary(companies.size(), active, companies.size() - active, 0);
        }

        @Override
        public List<AdminCompany> companies(String search, Instant from, int limit) {
            lastSearch = search;
            lastFrom = from;
            return companies.keySet().stream().map(id -> company(id, from).orElseThrow()).limit(limit).toList();
        }

        @Override
        public Optional<AdminCompany> company(UUID companyId, Instant from) {
            CompanyStatus status = companies.get(companyId);
            return status == null
                    ? Optional.empty()
                    : Optional.of(new AdminCompany(companyId, "Company", "e@e.test", status, Instant.EPOCH, "Ana",
                            "ana@e.test", true, null, 0, 0, 0,
                            plans.getOrDefault(companyId, com.invoicing.domain.billing.Subscription.free())));
        }

        @Override
        public boolean changeStatus(UUID companyId, CompanyStatus current, CompanyStatus next) {
            if (companies.get(companyId) != current) {
                return false;
            }
            companies.put(companyId, next);
            return true;
        }

        @Override
        public boolean changePlan(UUID companyId, com.invoicing.domain.billing.Subscription subscription) {
            plans.put(companyId, subscription);
            return true;
        }

        @Override
        public void registerAction(UUID adminId, String action, UUID companyId, String detail) {
            actions.add(new Action(adminId, action, companyId, detail));
        }

        @Override
        public List<AdminAction> actions(int limit) {
            return List.of();
        }

        com.invoicing.application.port.in.PlatformAdminUseCase.PlatformHealth health =
                new com.invoicing.application.port.in.PlatformAdminUseCase.PlatformHealth(0, 0, 0, 0, 0, 0,
                        java.math.BigDecimal.ZERO);
        List<com.invoicing.application.port.in.PlatformAdminUseCase.ExpiringCertificate> expiring = List.of();

        @Override
        public List<com.invoicing.application.port.in.PlatformAdminUseCase.LiveInvoice> recentInvoices(int limit) {
            return List.of();
        }

        @Override
        public com.invoicing.application.port.in.PlatformAdminUseCase.PlatformHealth health(java.time.Instant since) {
            return health;
        }

        @Override
        public List<com.invoicing.application.port.in.PlatformAdminUseCase.ExpiringCertificate> expiringCertificates(
                java.time.Instant before) {
            return expiring;
        }
    }

    static final class MutableClock extends Clock {

        private Instant now;

        MutableClock(Instant start) {
            this.now = start;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
