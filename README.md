# Fiskit

API REST de facturación electrónica argentina con JSON, más el panel de desarrolladores.
*REST API for Argentine electronic invoicing with JSON, plus the developer dashboard.*

**Documentación / Documentation:** [Guía en español](docs/GUIA.es.md) · [English guide](docs/GUIDE.en.md)

```
├── server/              API en Spring Boot / Spring Boot API (Java 21, Clean Architecture)
├── client/              Landing y dashboard en Next.js / Next.js landing and dashboard
├── docker/              Inicialización de PostgreSQL / PostgreSQL init scripts
├── docs/                Guías / Guides
└── docker-compose.yml   PostgreSQL 18 local, puerto 5433 / local PostgreSQL 18, port 5433
```

## Correr en local / Run locally

Requisitos / Requirements: Java 21, Maven, Node 20+, Docker Desktop.

```bash
# 1. Base de datos / Database
docker compose up -d

# 2. API en / on http://localhost:8080 (perfil "local": crea un usuario de demo / creates a demo user)
cd server
mvn spring-boot:run -Dspring-boot.run.profiles=local

# 3. Dashboard en / on http://localhost:3000
cd client
npm install
npm run dev
```

El perfil `local` lee `server/src/main/resources/application-local.yml`, y el dashboard lee
`client/.env.local` (plantilla en `client/.env.example`). Los dos tienen claves solo para desarrollo
y no se versionan. `INTERNAL_API_TOKEN` del dashboard debe coincidir con `app.panel.internal-token`
del servidor.

*The `local` profile reads `server/src/main/resources/application-local.yml` and the dashboard reads
`client/.env.local` (template in `client/.env.example`). Both hold development-only keys and are not
versioned. The dashboard's `INTERNAL_API_TOKEN` must match the server's `app.panel.internal-token`.*

**Entrar al dashboard local / Sign into the local dashboard:** http://localhost:3000/login con / with
`demo@example.com` / `demo-local-1234` (solo perfil `local` / `local` profile only), o creá una cuenta
en / or create an account at http://localhost:3000/signup.

**Panel de admin / Admin panel:** http://localhost:3000/admin con / with `admin@example.com` /
`admin-local-1234`.

En local los emails no se envían: el texto con el enlace aparece en el log del backend.
*Locally emails are not sent: the text with the link shows up in the backend log.*

## Producción / Production

Variables del backend / Backend variables:

| Variable | Para qué / What for |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `DB_MIGRATION_USERNAME`, `DB_MIGRATION_PASSWORD` | PostgreSQL (la app y las migraciones usan roles distintos / app and migrations use different roles) |
| `APP_KEK_ID`, `APP_KEK_BASE64`, `APP_CUIT_HMAC_KEY_BASE64` | Claves maestras / master keys |
| `APP_INTERNAL_TOKEN` | Secreto compartido con el dashboard / secret shared with the dashboard |
| `APP_DASHBOARD_URL` | URL pública del dashboard, para los enlaces de los emails / public dashboard URL for email links |
| `APP_EMAIL_PROVIDER=resend`, `RESEND_API_KEY`, `APP_EMAIL_FROM` | Envío de emails con Resend / email delivery with Resend |
| `APP_ADMIN_EMAIL`, `APP_ADMIN_PASSWORD` | Primer admin; quitar la contraseña después del primer arranque / first admin; remove the password after the first start |

Variables del dashboard / Dashboard variables: `BACKEND_URL`, `INTERNAL_API_TOKEN`, `DEPLOYMENT_ID`
y / and `NEXT_SERVER_ACTIONS_ENCRYPTION_KEY` (ver / see `client/.env.example`).

Imágenes / Images: `server/Dockerfile` y / and `client/Dockerfile`. Para desplegar sin cortes, ver la
sección "Despliegues sin cortes" de la guía. *For zero-downtime deploys, see "Zero-downtime deploys"
in the guide.*

## Tests

```bash
cd server
mvn verify    # unitarios + integración con Testcontainers / unit + integration with Testcontainers (requiere Docker / requires Docker)
```
