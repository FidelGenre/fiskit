# Project guide: Fiskit

> Versión en español: [GUIA.es.md](GUIA.es.md)

This guide explains what the product is, what we have built so far, how the code is organized and how
each part works. It is meant both to understand the state of the project and to help a new person
start working on it.

The product is called **Fiskit** (fiscal + kit). The code deliberately uses generic names (`invoicing`, `app`), and
the visible name is defined in a single place (see [Product name](#product-name)).

---

## 1. What it is

An API that lets software companies issue **Argentine electronic invoices** without integrating
directly with the tax authority's web services (ARCA, formerly AFIP).

A direct integration is hard: it requires SOAP and XML, signing requests with X.509 certificates in
CMS format, requesting and storing access tickets that last 12 hours, keeping each voucher's
sequential numbering and handling service outages without duplicating invoices.

Our API does all of that. The client sends a simple JSON and gets back a JSON with the **CAE** (the
code that authorizes the invoice). The experience aims to feel like Stripe: `sk_test_` and `sk_live_`
keys, clear errors, idempotency and a developer dashboard.

---

## 2. What we have done so far

| Stage | What was built |
|---|---|
| 1. Foundation | Layered structure (Clean Architecture), multi-tenant PostgreSQL schema with Row Level Security, project dependencies. |
| 2. Authentication with the tax authority (WSAA) | CMS signing with BouncyCastle, SOAP client, ticket parsing, ticket cache shared across servers, mandatory waits after errors. |
| 3. Invoicing (WSFE) | Validated invoice model, WSFEv1 SOAP client, issuing use case with sequential numbering, idempotency and reconciliation. |
| 4. Public API | `POST /v1/invoices` and `GET /v1/invoices/{id}`, API key authentication, stable error format, OpenAPI docs. |
| 5. Dashboard backend and credentials | Internal API for the dashboard, encrypted certificate upload (envelope encryption), API key management, metrics and logs. |
| 6. Dashboard (Next.js) | Public landing page and a dashboard with Overview, API Keys, Certificates and Logs. |
| 7. Structure and naming | Split into `server/` and `client/`; neutral names for the tax authority (`authority`) and the brand. |
| 8. Scalability | Background reconciler, Java 21 virtual threads, configurable connection pool. |
| 9. Accounts | Company sign-up, password login (Argon2id), brute-force lockout, opaque sessions in an httpOnly cookie, and logout. |
| 10. Rate limits | Public API rate limiting per company and environment, plus login and sign-up per IP, with counters shared in PostgreSQL. |
| 11. Emails | Email verification and password reset with single-use links. Sent with Resend through a queue with retries. |
| 12. Platform admin | `/admin` panel to operate Fiskit: every company, suspend and reactivate, and an audit log. |
| 13. Zero-downtime deploys | Graceful shutdown, health probes, Dockerfiles, version-skew protection in the dashboard, and CI. |
| 14. Connect to ARCA | Dashboard wizard: generates the key and the certificate request, walks through the steps on ARCA, tests the connection and stores the default point of sale. |
| 15. Spanish and English | Website and dashboard in Spanish by default with an ES / EN switch; emails in each person's language; public API errors always in English. |

Test status: **223 unit tests and 54 integration tests** (against real PostgreSQL with
Testcontainers). It has **not yet been tested against the real tax authority with a valid
certificate**: that is planned for the final testing stage.

---

## 3. How it is organized

```
├── server/              Spring Boot API (Java 21)
├── client/              Next.js landing page and dashboard
├── docker/              PostgreSQL initialization for development
├── docs/                This guide
└── docker-compose.yml   Local PostgreSQL (port 5433)
```

### Server: Clean Architecture

Server code lives in `server/src/main/java/com/invoicing/` and is split into four layers.
**Dependencies only point inward**: infrastructure and presentation know the application layer, the
application layer knows the domain, and the domain knows nothing else. An ArchUnit test
(`ArchitectureTest`) fails the build if anyone breaks this rule.

| Layer | Folder | Contents | Examples |
|---|---|---|---|
| Domain | `domain/` | Business rules in plain Java, no frameworks | `InvoiceData` (validates amounts, VAT, CUIT), `AccessTicket` |
| Application | `application/` | Use cases and the ports (interfaces) they need | `IssueInvoiceService`, `AuthorityInvoicingPort` |
| Infrastructure | `infrastructure/` | Port implementations: database, SOAP, encryption | `WsfeSoapClient`, `InvoiceJdbcRepository`, `LocalKeyWrapper` |
| Presentation | `presentation/` | HTTP entry point: controllers, JSON DTOs, security, errors | `InvoiceController`, `ApiKeyAuthenticationFilter` |

**Why:** if the tax authority, the database or the web framework changes, an infrastructure adapter
is replaced without touching the business rules. And the important logic can be tested without
starting anything.

Naming convention: all code (classes, methods, variables, comments, tests and logs) is in **English**.
The public API and the database use English snake_case, like international APIs. What people read
(website, dashboard and emails) is in Spanish by default, or in English if the person picks it in the
ES / EN switch. Public API errors are always in English.

Languages:
- **Server:** texts live in `server/src/main/resources/i18n/messages.properties` (English) and
  `messages_es.properties`. Errors carry a key (`Message`). The public API (`/v1`) always answers in English,
  like most developer APIs: integrations rely on the stable `code`. The internal API answers in the
  dashboard's language, which the dashboard sends in `Accept-Language` (`Content-Language` says which one was
  used). Each person's emails go in the dashboard language they used at sign-up or at the last login
  (`users.locale`). A test checks that both files have the same keys and that every key used in the code exists.
- **Dashboard:** texts live in `client/lib/i18n/messages/es.ts` and `en.ts` (TypeScript fails if a text is
  missing). Every page is under `app/[lang]`; the proxy reads the `lang` cookie that the switcher sets (Spanish
  without it) and rewrites the URL, so addresses have no prefix (`/dashboard`) and each language is still a
  static page.
- Messages that come from ARCA (observations and errors in an invoice) are shown as ARCA sends them, in Spanish.

### Client: Next.js

| Folder | Contents |
|---|---|
| `client/app/[lang]/page.tsx` | Public landing page |
| `client/app/[lang]/dashboard/` | Dashboard: Overview, Connect to ARCA, API Keys, Certificates, Logs |
| `client/app/api/internal/` | Proxy to the server's internal API (adds the internal token) |
| `client/components/` | UI components (shadcn style), dashboard and landing components |
| `client/lib/` | Backend access, types, utilities and the product name |

---

## 4. How it works

### 4.1 Issuing an invoice

```mermaid
sequenceDiagram
    participant C as Client
    participant API as Our API
    participant DB as PostgreSQL
    participant WSAA as WSAA (authority)
    participant WSFE as WSFE (authority)
    C->>API: POST /v1/invoices (JSON + Idempotency-Key)
    API->>DB: Stores the invoice as PENDING
    API->>WSAA: Requests a ticket (only if none is valid)
    API->>DB: Takes the point-of-sale numbering lock
    API->>WSFE: Last authorized number
    API->>DB: Stores the number (PROCESSING)
    API->>WSFE: Requests the CAE
    WSFE-->>API: CAE approved or rejection
    API->>DB: AUTHORIZED or REJECTED
    API-->>C: 200 with CAE, or 400 with the reasons
```

Key points:

- **Sequential numbering:** the tax authority requires consecutive numbers per CUIT, point of sale
  and voucher type. A PostgreSQL lock (`pg_try_advisory_xact_lock`) ensures only one issuing per
  combination is in progress, even across several servers.
- **The number is stored before requesting the CAE.** If the response is lost (timeout), the invoice
  stays in `RECONCILING` with its number, and the authority is queried before issuing again. A retry
  therefore never creates a duplicate voucher.
- **Idempotency:** with the same `Idempotency-Key` and the same data, the API returns the same
  invoice or resumes issuing it. With different data it responds 409.
- **Rejections:** a rejection from the authority is a result (400 with `authority_errors`), not an
  outage. The number is released because the authority did not consume it.

Invoice states: `PENDING` → `PROCESSING` → `AUTHORIZED` / `REJECTED`, or `RECONCILING` when the
outcome is uncertain.

### 4.2 Access ticket (WSAA)

To use WSFE you must present a ticket (Token + Sign) issued by WSAA, valid for 12 hours.

1. The request (LoginTicketRequest) is built and signed in CMS with the client's certificate.
2. It is sent to WSAA and the ticket is stored **encrypted** in `access_tickets`, shared by all
   servers.
3. It is reused while valid: WSAA rejects requesting another one too early.
4. After an error, the wait required by the specification is honored (60 seconds for transient
   errors, longer for the rest), recorded in `wsaa_backoffs` for every instance.

### 4.3 Background reconciliation

Every 60 seconds a task looks for invoices in `PROCESSING` or `RECONCILING` unchanged for more than
2 minutes and queries the tax authority:

- If the voucher exists and matches (document type and number, date and total), the invoice becomes
  `AUTHORIZED` with its CAE.
- If it does not exist, it goes back to `PENDING` without a number and can be retried.
- If the authority does not respond, it stays as it was for the next run.

It uses the same lock as issuing, so it is safe to run on several servers at once.

### 4.4 Authentication

| Surface | Used by | How it authenticates |
|---|---|---|
| `/v1/**` (public API) | Clients | `Authorization: Bearer sk_test_...` or `sk_live_...`. Only the key's SHA-256 is stored. |
| `/internal/auth/**` (sign-up, login, logout, verification and reset) | Only the dashboard server | Shared internal token. It never reaches the browser. |
| `/internal/admin/auth/**` (admin login) | Only the dashboard server | Shared internal token. |
| `/internal/admin/**` (admin panel) | Only the dashboard server | Internal token + `X-Admin-Session-Token`. An admin session does not work on company routes, nor the other way around. |
| `/internal/**` (rest of the dashboard) | Only the dashboard server | Internal token + `X-Session-Token` with the person's session. The company comes from the session, never from a header. |

The key prefix sets the environment: `sk_test_` issues against the testing environment and
`sk_live_` against production. An invoice created in one environment is not visible from the other.

### 4.5 Dashboard accounts and sessions

1. **Sign-up:** the person enters company, name, email and password. The backend creates the company
   and its owner user in a single transaction and opens a session.
2. **Passwords** are stored with Argon2id (19 MiB, 2 iterations), the algorithm OWASP recommends.
3. **Session:** a random 256-bit token (`ses_...`). Only its SHA-256 is stored. The Next.js server
   keeps it in an `httpOnly`, `SameSite=Lax` cookie, so browser JavaScript cannot read it. It lasts
   7 days (`APP_SESSION_DURATION`).
4. **Every dashboard request** carries the internal token and the session token. The backend validates
   the session (exists, not expired or revoked, user and company active) and derives the company from it.
5. **Brute force:** after 5 wrong passwords in a row the account is locked for 15 minutes. While
   locked, not even the right password gets in.
6. **No email leaks:** an unknown email answers the same way, and takes as long, as a wrong password.
7. **Logout** revokes the token in the database and deletes the cookie.

The `local` profile has a demo user (`demo@example.com` / `demo-local-1234`, at `/login`) and a
platform admin (`admin@example.com` / `admin-local-1234`, at `/admin`).

### 4.6 Emails: verification and password reset

- **Verification:** on sign-up the person gets a link (`/verify-email?token=vfy_...`) valid for 48
  hours. Until confirmed they can use test mode but cannot create `sk_live_` keys (403
  `email_not_verified`). The dashboard shows a notice with a button to resend it.
- **Reset:** "Forgot your password?" sends a link (`/reset-password?token=rst_...`) valid for 1 hour
  and usable once. The answer is the same whether or not the email has an account. Changing the
  password closes every session and sends a notice email.
- **Links:** like sessions, they are random 256-bit tokens; only their SHA-256 is stored. Requesting a
  new link invalidates the previous one.
- **Email outbox:** emails are stored in `email_outbox` first and a task sends them every 5 seconds.
  If Resend fails, it retries with growing waits (30 s, 1 min, 2 min... up to 8 attempts). If the
  server restarts mid-deploy, the email is not lost: another server picks it up. Each send uses the
  outbox id as `Idempotency-Key`, so a retry never sends the email twice. Once sent, the body (which
  had the link) is deleted.
- **Provider:** `APP_EMAIL_PROVIDER=resend` with `RESEND_API_KEY` and `APP_EMAIL_FROM` (e.g.
  `Fiskit <no-reply@fiskit.com.ar>`; the domain must be verified in Resend). Replies go to `APP_EMAIL_REPLY_TO`
  (default `fiskitcontact@gmail.com`). Locally it uses `log`:
  nothing is sent and the text, with the link, shows up in the backend log.
- **Email links** point to `APP_DASHBOARD_URL` (in production, the public dashboard URL).

### 4.7 Platform admin

A separate panel (`/admin`) for whoever operates Fiskit, not for companies:

- **Companies:** all of them, with owner, whether the email is verified, live invoices this month,
  active keys and last login. Search by name or email.
- **Suspend / reactivate:** suspending requires a reason and immediately cuts the company's access to
  the dashboard and the API.
- **Activity:** every login and change, with who, when and why. The table (`admin_audit_log`) cannot
  be modified or deleted.
- **How an admin is created:** never through public sign-up. On startup, if `APP_ADMIN_EMAIL` and
  `APP_ADMIN_PASSWORD` (at least 12 characters) are set and that admin does not exist, it is created.
  An existing admin is never touched, so restarting does not change its password. Remove
  `APP_ADMIN_PASSWORD` from the environment after the first start.
- **Separate sessions:** another table, token (`adm_...`) and cookie (`admin_session`), lasting 8
  hours (`APP_ADMIN_SESSION_DURATION`). Same brute-force lockout as companies.
- **Cross-company reads:** invoices have Row Level Security. To count them, the admin uses a separate
  policy (`platform_admin_read`) that only allows READS and only inside a transaction that enables
  it; companies still see only their own data.

### 4.8 Rate limits

| What | Default limit | Per |
|---|---|---|
| Public API with `sk_live_` | 600 requests per minute | Company |
| Public API with `sk_test_` | 300 requests per minute | Company |
| Login | 30 attempts every 15 minutes | IP (on top of the 5-failure lockout per account) |
| Company sign-up | 5 per hour | IP |
| Password reset and email verification | 10 per hour | IP |

- Every public API response reports `X-RateLimit-Limit`, `X-RateLimit-Remaining` and
  `X-RateLimit-Reset` (seconds). Past the limit it answers 429 with `Retry-After` and the error
  `rate_limit_error` / `rate_limited`.
- Counters live in PostgreSQL (an `UNLOGGED` table, `rate_limit_counters`), so the limit holds
  across several servers. Each request adds one with a single atomic upsert.
- IPs are stored as hashes, never in plain text. The dashboard server sends the IP in
  `X-Client-Ip`; the backend only trusts it because those routes require the internal token.
- A scheduled task deletes old counters every 10 minutes.
- Values are set with `APP_RATE_LIMIT_API_LIVE`, `APP_RATE_LIMIT_API_TEST`, `APP_RATE_LIMIT_LOGIN`
  `APP_RATE_LIMIT_SIGNUP` and `APP_RATE_LIMIT_RECOVERY`.

### 4.9 Encrypted certificates (envelope encryption)

When a client uploads its certificate and private key:

1. It checks that the key matches the certificate, that the certificate is valid and that the CUIT
   matches the certificate's (`SERIALNUMBER`).
2. A random data key (DEK) is generated for that credential.
3. The CUIT, certificate and private key are encrypted with AES-256-GCM using the DEK.
4. The DEK is encrypted ("wrapped") with a master key (KEK) kept outside the database.
5. The CUIT is also stored as an HMAC so it can be searched without storing it in plain text.

Today the KEK lives in the configuration (`LocalKeyWrapper`). In production it should be replaced
with a KMS (AWS KMS, Google Cloud KMS, Vault) by implementing the `KeyWrapper` interface.

### 4.10 "Connect to ARCA" wizard

Page `/dashboard/connect`, one per environment (the one selected at the top of the dashboard):

1. **Certificate request.** The server generates a 2048-bit RSA key and the CSR with the subject ARCA
   expects (`C=AR, O=company name, CN=alias, SERIALNUMBER=CUIT n`). The key is stored encrypted in
   `credential_requests`, like a certificate, and is valid for 30 days. The company only downloads the `.csr`.
2. **Steps on ARCA**, explained in the dashboard. They are the only ones that cannot be automated: the
   company does them with its tax password (WSASS for testing; Digital Certificates, Relationship
   Administrator and points of sale for production).
3. **Upload the certificate.** No key needed: the one from the request is used. If the certificate does
   not match that request, the error says so. Uploading certificate and key together still works.
4. **Test the connection.** Requests a WSAA ticket and calls `FEParamGetPtosVenta`. Each step explains
   what is missing (service not authorized, certificate from the other environment, CUIT not
   represented, no points of sale). It issues no vouchers.
5. **Default point of sale** (`authority_settings`): used when an invoice arrives without `point_of_sale`.

Everything ARCA-specific stays behind the `AuthorityAuthenticationPort` and `AuthorityInvoicingPort` ports.

---

## 5. Security

- **Row Level Security:** each transaction sets the tenant and PostgreSQL filters every row of
  credentials, tickets, invoices and logs. Even with a bug in a query, a client cannot see another
  client's data.
- **Least privilege:** the application cannot delete invoices or modify the history (`invoice_logs`
  is insert-only, enforced by permissions and a trigger).
- **Secrets:** API keys and session tokens stored as hashes; passwords with Argon2id; certificates,
  private keys and tickets encrypted.
- **CSRF:** the session cookie is `SameSite=Lax`, and the dashboard proxy also rejects writes that do
  not come from the same origin.
- **Errors:** no internal detail (SOAP, SQL, stack traces) reaches the client. Every response carries
  a `Request-Id` for support.
- **Pending before going public:** HTTPS, verifying the sender domain in Resend, and making the
  production proxy overwrite `X-Forwarded-For` (otherwise the IP used for limits could be spoofed).

---

## 6. Database

| Table | Purpose |
|---|---|
| `tenants` | Client companies |
| `api_keys` | API keys (hash only) |
| `users` | People who sign into the dashboard (password with Argon2id) |
| `user_sessions` | Dashboard sessions (token hash only) |
| `rate_limit_counters` | Rate limit counters (`UNLOGGED`, cleaned up automatically) |
| `email_tokens` | Single-use email links (hash only) |
| `email_outbox` | Queue of emails to send, with retries |
| `platform_admins` | Platform admins |
| `admin_sessions` | Admin panel sessions (token hash only) |
| `admin_audit_log` | What each admin did; cannot be modified or deleted |
| `credentials` | Encrypted certificate, private key and CUIT per tenant and environment |
| `credential_requests` | Private key generated by the wizard while the company obtains the certificate (encrypted, expires after 30 days) |
| `authority_settings` | Default point of sale per company and environment |
| `access_tickets` | Encrypted WSAA tickets, shared across servers |
| `wsaa_backoffs` | Mandatory waits after WSAA errors |
| `invoices` | Current state of each invoice |
| `invoice_logs` | Immutable history of each invoice |

Migrations live in `server/src/main/resources/db/migration/` and Flyway applies them on startup.

---

## 7. Public API

| Method | Path | What it does |
|---|---|---|
| `POST` | `/v1/invoices` | Issues an invoice. 200 authorized, 202 uncertain outcome, 400 invalid or rejected. `point_of_sale` is optional if the company chose a default. |
| `GET` | `/v1/invoices/{id}` | Current state of an invoice |

Error format:

```json
{ "error": { "type": "authority_error", "code": "certificate_invalid",
             "message": "...", "param": "...", "request_id": "req_..." } }
```

Error types: `invalid_request_error`, `authentication_error`, `idempotency_error`, `authority_error`,
`rate_limit_error` (429), `api_error`. The full reference is at `/swagger-ui.html` while the server is running.

---

## 8. Scalability

### What is already in place

- **Stateless servers:** instances can be added behind a load balancer. Everything shared (tickets,
  waits, locks) lives in PostgreSQL.
- **Safe concurrency:** PostgreSQL locks for numbering and ticket renewal; waiting requests release
  their connection meanwhile.
- **Virtual threads (Java 21):** waiting on the tax authority costs almost no resources.
- **Indexes** for frequent queries, including a partial index for in-progress invoices.
- **Bounded writes:** each API key's last use is updated at most once per minute.

### Zero-downtime deploys

Shipping a new version cuts nobody off if the host does a rolling deploy: it starts the new version,
waits until it is ready, moves traffic to it, and only then stops the old one.

| Piece | What it does |
|---|---|
| Graceful shutdown | On SIGTERM the backend stops accepting requests and waits up to 30 s for in-flight ones (an invoice is never cut in half). Scheduled tasks finish too. |
| Health probes | `/actuator/health/readiness` (ready for traffic, includes the database) and `/actuator/health/liveness` (the process responds). The dashboard has `/api/health`. |
| Sessions in the database | Nobody loses their session when switching servers or versions. |
| Queued emails | A restart neither loses nor duplicates emails (see 4.6). |
| Compatible migrations | Flyway migrates on startup. Each migration must also work with the previous code version, since both run side by side for a few seconds: add nullable columns and new tables; to rename or drop, do it over two releases (stop using it first, drop it later). |
| Version skew in the dashboard | A different `DEPLOYMENT_ID` per version: if a browser open on the old version talks to the new one, Next reloads the page instead of failing. A fixed `NEXT_SERVER_ACTIONS_ENCRYPTION_KEY` across versions and instances: without it, forms opened before the deploy fail. |
| Docker images | `server/Dockerfile` and `client/Dockerfile`: unprivileged user, and the process as PID 1 so it receives the shutdown signal. |
| CI | `.github/workflows/ci.yml` runs every test, type check, lint and build on each push: nothing failing gets deployed. |

On the host: a grace period of at least 40 s, the readiness probe for traffic, and the liveness probe
for restarts.

### Known limits and how to address them

| Limit | Impact | Proposed solution |
|---|---|---|
| Issuing is synchronous: the client waits for the tax authority | Responses take several seconds | Asynchronous issuing with a queue and webhooks, like Stripe |
| Each in-progress issuing uses 2 connections | The pool limits concurrent points of sale | Tune `DB_POOL_SIZE`; later, a lock service outside the database |
| Serial numbering per point of sale | One invoice at a time per point of sale (required by the authority) | Use several points of sale, or send batches in a single WSFE call |
| The reconciler walks tenants one by one | Slow with tens of thousands of tenants | Dedicated database role for internal jobs with a single global query |
| `invoice_logs` grows forever | Very large table over the years | Monthly partitioning |
| The plan's monthly quota is reported but not enforced | A client can issue more than its plan | Enforce the quota when issuing, per plan |
| Each API request adds a PostgreSQL write for the limit | Extra database load under heavy traffic | Move the counters to Redis |
| Basic observability | Hard to diagnose in production | Metrics (Micrometer), distributed tracing and alerts |

---

## 9. Running it

Requirements: Java 21, Maven, Node 20 or newer and Docker Desktop.

```bash
docker compose up -d                                   # PostgreSQL on port 5433
cd server && mvn spring-boot:run -Dspring-boot.run.profiles=local   # API on :8080
cd client && npm install && npm run dev                # Dashboard on :3000
```

Server tests: `cd server && mvn verify` (integration tests need Docker).

Local configuration (`server/src/main/resources/application-local.yml` and `client/.env.local`)
holds development-only keys and is not versioned. To sign into the local dashboard use
`demo@example.com` / `demo-local-1234`, or create an account at http://localhost:3000/signup. Admin
panel: http://localhost:3000/admin with `admin@example.com` / `admin-local-1234`.

Locally emails are not sent: the text, with the verification or reset link, shows up in the backend
log.

---

## 10. Decisions and next steps

### Product name

The visible name lives in two places: `client/lib/brand.ts` (`PRODUCT_NAME`) and
`app.product-name` in `server/src/main/resources/application.yml`. Changing those two lines updates
the logo, the landing page, the titles and the OpenAPI docs.

### Pending

1. **Resend in production:** create the account, verify the domain (`fiskit.com.ar`) and set
   `RESEND_API_KEY`.
2. **Invite teammates** and two-factor authentication (2FA), starting with the admin.
3. **Real test against the tax authority** with a testing certificate, and confirm whether it accepts
   SHA-256 signatures.
4. **KMS** for the master key in production.
5. **Asynchronous issuing and webhooks.**
6. **Quotas** per plan, enforced when issuing.
7. **Taxes** (perceptions, internal taxes), not supported yet.
8. **Plan pricing** (currently "to be defined").
