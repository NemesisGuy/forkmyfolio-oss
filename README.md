# ForkMyFolio

A self-hosted, multi-user portfolio platform. Users manage their professional
portfolio content through an administration dashboard and publish it as a
fast, server-rendered public website — with PDF, Markdown, and vCard export,
optional web analytics, and full account backup/restore.

> **Status:** actively developed, with published stable releases. See
> [`backend/changelog.md`](backend/changelog.md) and the repository tags for
> release notes. **Live demo:** <https://forkmyfolio.nemesisnet.co.za/nemesis>.

[![Live Demo](https://img.shields.io/badge/Live-Demo-brightgreen?style=for-the-badge)](https://forkmyfolio.nemesisnet.co.za/nemesis)
[![Latest Release](https://img.shields.io/badge/release-v1.4.8.3-blue?style=for-the-badge)](https://github.com/NemesisGuy/forkmyfolio-oss/releases/tag/v1.4.8.3)
[![License](https://img.shields.io/badge/License-MIT-yellow?style=for-the-badge)](LICENSE)

## Screenshots

**Public portfolio (server-rendered):**

![Public portfolio page](docs/images/public-portfolio.png)

**Admin dashboard:**

![Admin dashboard](docs/images/admin-dashboard.png)

**User management with compact row actions:**

![Admin user management](docs/images/admin-user-management.png)

## Core functionality

- **Portfolio management** - profile, skills, projects (including a
  lightweight **Additional Projects** overflow list), experience,
  qualifications, testimonials, and site settings, managed per user through
  the administration dashboard.
- **Multi-format presentations** - owners configure independent Website /
  Brief CV / Full CV presentations (per-format sections, ordering and
  per-item tri-state visibility) with a real export-pipeline preview;
  visitor (PUBLIC) exports always mirror the public site.
- **Public portfolio sites** — each user's portfolio is served as a
  server-rendered (SSR) public website addressed by slug, including
  `robots.txt` and `sitemap.xml` generation and a configurable
  search-engine indexability switch.
- **Portfolio export** — download a portfolio as **PDF**, **Markdown**
  (GitHub-friendly `.md`), or **vCard**.
- **Authentication** — JWT access tokens with refresh-token rotation,
  registration, login, logout, and password verification endpoints.
- **Guest passes** — time-limited guest access to protected portfolio
  content via guest login.
- **Job application tracker** - users can record and track job applications
  in a 13-state pipeline, with search/filters (including an "All" view),
  a drag-and-drop Kanban board, a due-date dashboard widget, and CSV export
  of the current filtered selection.
- **Announcements** — administrator-published announcements.
- **Web analytics** — integration with **Umami** and **Google Analytics 4**
  (GA4); analytics provider credentials are stored encrypted at rest
  (AES-256-GCM) and can be managed per user.
- **Backup & restore** — users can export a full account backup and restore
  from it; administrators can manage backups centrally.
- **Contact messages** — visitors can send messages; users manage them in
  the dashboard.
- **Policies** — servable policy documents (e.g. privacy policy) per site.
- **Caching** — Redis-backed application caching.

## Architecture overview

Three applications plus infrastructure, fronted by a single reverse proxy:

```
                    ┌─────────────────────────────┐
  browser ────────► │  nginx reverse proxy (:80)  │  ← the only published port
                    └──────────┬──────────────────┘
             ┌─────────────────┼─────────────────────┐
             ▼                 ▼                     ▼
      ┌──────────────┐  ┌──────────────┐   ┌──────────────────┐
      │ frontend-    │  │ frontend-    │   │  backend (Spring │
      │ admin (Vue   │  │ public       │   │  Boot, Java 21)  │
      │ 3 SPA) /admin│  │ (Nuxt 4 SSR) │   │  REST API /api/v1│
      └──────────────┘  └──────────────┘   └───────┬──────────┘
                                                   ▼
                                     ┌────────────────────────┐
                                     │ MySQL 8 · Redis 7      │
                                     └────────────────────────┘
```

- **`backend/`** — Spring Boot REST API (`/api/v1`). Owns all data, business
  logic, authentication, PDF/Markdown/vCard generation, and analytics
  integration. Serves actuator health at `/actuator/health`.
- **`frontend-admin/`** — Vue 3 + Vite single-page application for portfolio
  administration, served by nginx. The API base URL is injected at container
  start (`entrypoint.sh` renders `config.js`), so one image works behind any
  proxy path.
- **`frontend-public/`** — Nuxt 4 SSR application rendering the public
  portfolio sites. It calls the backend server-side
  (`NUXT_API_BASE_URL=http://app:8080/api/v1`) and client-side
  (`NUXT_PUBLIC_API_BASE_URL=/api/v1`).
- **`deploy/proxy/`** — small nginx reverse-proxy image. In `same-host` mode
  it routes `/api` → backend, the admin dashboard → the Vue SPA, and
  everything else → the Nuxt public site, all on one port. Configuration is
  validated at container start; an invalid configuration aborts startup
  instead of silently serving a stale default.

## Technology stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot, Spring Security (JWT), Flyway migrations, OpenPDF 3.0.5 (PDF), ZXing 3.5.3 (QR) |
| Database | MySQL 8 |
| Cache | Redis 7 |
| Admin frontend | Vue 3, Vite, Pinia, Bootstrap, Vitest, Playwright |
| Public frontend | Nuxt 4 (SSR), Vitest |
| Proxy | nginx (envsubst templating, startup validation) |
| Deployment | Docker, Docker Compose |

<p>
  <img src="https://img.shields.io/badge/Java-007396?logo=java&logoColor=white" alt="Java" />
  <img src="https://img.shields.io/badge/Spring%20Boot-6DB33F?logo=spring&logoColor=white" alt="Spring Boot" />
  <img src="https://img.shields.io/badge/Vue.js-42B883?logo=vue.js&logoColor=white" alt="Vue.js" />
  <img src="https://img.shields.io/badge/Nuxt-42B883?logo=nuxt&logoColor=white" alt="Nuxt" />
  <img src="https://img.shields.io/badge/TypeScript-3178C6?logo=typescript&logoColor=white" alt="TypeScript" />
  <img src="https://img.shields.io/badge/Python-3776AB?logo=python&logoColor=white" alt="Python" />
  <img src="https://img.shields.io/badge/MySQL-4479A1?logo=mysql&logoColor=white" alt="MySQL" />
  <img src="https://img.shields.io/badge/Redis-DC382D?logo=redis&logoColor=white" alt="Redis" />
  <img src="https://img.shields.io/badge/Docker-2496ED?logo=docker&logoColor=white" alt="Docker" />
  <img src="https://img.shields.io/badge/Nginx-009639?logo=nginx&logoColor=white" alt="Nginx" />
</p>

## Requirements

- Docker Engine 24+ and Docker Compose v2 (the example stack builds all
  images from source; no local toolchain is required to run it).
- To develop without Docker:
  - Backend: JDK 21, Maven 3.9+ (a Docker-based build also works).
  - Frontends: Node.js 20 or 22, npm 10.

## Installation & Docker deployment

```bash
git clone <repository-url> forkmyfolio
cd forkmyfolio
cp .env.example .env
# edit .env — every value is a placeholder that MUST be replaced
docker compose -f docker-compose.example.yml up -d --build
```

This builds four images from source (backend, admin frontend, public
frontend, proxy) and starts MySQL and Redis from official images. The proxy
publishes **port 8089** on the host by default — override it by setting
`FMF_HOST_PORT` in `.env` if that port is already in use on your machine.

First startup takes a few minutes: the backend applies all database
migrations (Flyway) and initializes initial data before it reports healthy.

## Configuration

All configuration is environment-driven. Copy `.env.example` to `.env` and
set every value — the example compose file fails fast if a required variable
is missing.

| Variable | Purpose |
|---|---|
| `DB_PASSWORD` | MySQL **root** password (used only by the database container) |
| `DB_APP_PASSWORD` | MySQL password for the **application** account (kept separate from root) |
| `DB_USERNAME` | Application database username |
| `JWT_SECRET_KEY` | JWT signing secret — 96-byte Base64 (128 chars). Generate: `openssl rand -base64 96` |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | Initial administrator account; see below |
| `APP_CORS_ALLOWED_ORIGINS` | Comma-separated origins allowed by the browser-facing CORS policy |
| `APP_COOKIE_SECURE` | Set `true` behind HTTPS, `false` for plain-HTTP local validation |
| `APP_COOKIE_SAMESITE`, `APP_SECURITY_COOKIE_DOMAIN` | Cookie hardening for detached/cross-site deployments |
| `APP_RATELIMIT_*` | Optional numeric budgets for the backend rate limiter (guest/auth general, download, analytics capacities and refill periods). Defaults are unchanged from the hardcoded limits; invalid/non-positive values fall back to the defaults. Names and defaults are in `.env.example`. |
| `ANALYTICS_ENCRYPTION_KEY` | AES-256-GCM key, Base64, exactly 32 bytes (`openssl rand -base64 32`). Encrypts stored analytics provider credentials. **Rotating it invalidates stored analytics credentials.** |
| `NUXT_PUBLIC_INDEXABLE` | `true` allows search-engine crawling of public sites; `false` for private deployments |
| `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET`, `GITHUB_CLIENT_ID` / `GITHUB_CLIENT_SECRET` | Backend OAuth2 registrations. Their API handlers exist, but the SPA does **not** render buttons for these ids — they remain backend-only UI-wise unless a frontend provider descriptor is added. Register the callback URL with the provider out-of-band; the built-in defaults point at localhost. |
| `KEYCLOAK_CLIENT_ID`, `KEYCLOAK_CLIENT_SECRET`, `KEYCLOAK_ISSUER_URI` | Backend-only OIDC registration values for a Keycloak realm/client. Set these only when enabling the Keycloak provider; never in a frontend build or a repository file. |
| `APP_OAUTH2_AUTHORIZEDREDIRECTURIS` | Comma-separated allowlist of callback redirect URIs used by the backend OAuth2/OIDC flow. Must include the deployed SPA origin's `/oauth2/redirect` when social login is enabled. |
| `VITE_SOCIAL_LOGIN_ENABLED`, `VITE_SOCIAL_PROVIDERS` | Non-secret SPA runtime flags (`config.js`, injected at container start). `true` plus a comma-separated provider id (currently `keycloak`) renders a vendor-neutral **"Sign in with SSO"** alternative on **`/login` and `/register`**. Disabled by default; no issuer URL or secret is exposed in built assets. |

The application database user is deliberately separate from the MySQL root
account: the application never needs root privileges.

### Social / OIDC login (opt-in)

The stack now ships the full Keycloak/OIDC path, but it is **disabled by
default**. To enable it:

1. Configure the provider only in your git-ignored `.env`:
   `KEYCLOAK_CLIENT_ID`, `KEYCLOAK_CLIENT_SECRET`, `KEYCLOAK_ISSUER_URI`
   (and `APP_OAUTH2_AUTHORIZEDREDIRECTURIS` for the callback allowlist).
   Deploying Keycloak itself is out of scope — it is an external IdP.
2. Set `VITE_SOCIAL_LOGIN_ENABLED=true` and `VITE_SOCIAL_PROVIDERS=keycloak`
   to show the vendor-neutral "Sign in with SSO" alternative on the SPA's
   `/login` and `/register` pages — never in the public-site navbar.
3. Register the provider callback URL (`/oauth2/callback/keycloak` on the
   deployed host, plus the SPA's `/oauth2/redirect` as an authorized redirect
   URI) with your IdP. Real issuer URLs and credentials never belong in any
   repository file, Docker image or built asset.

Flow: the button opens the backend's `/oauth2/authorize/keycloak` with a
`redirect_uri` derived from the browser's own origin (so no hostname is baked
into the build) → the IdP posts back to `/oauth2/callback/keycloak` → the
backend issues the app JWT and an HttpOnly refresh cookie → it redirects to the
SPA at `/oauth2/redirect?token=...`, which consumes the token like a password
login, fetches the account and navigates to the dashboard. The proxy routes
`/oauth2/**` to the backend and serves the SPA's `/oauth2/redirect` view from
the frontend (same-host mode); no `/oauth2/**` request reaches Nuxt. Google and
GitHub registrations remain backend-only in the UI.

## Initial admin setup

The administrator account is provisioned from the `ADMIN_EMAIL` and
`ADMIN_PASSWORD` environment variables **only when no admin account exists yet**
(set-once bootstrap). Once created, the stored password hash is left alone on
restart: change it in the admin UI. A lost password requires a deliberate
database reset; updating `ADMIN_PASSWORD` alone does **not** reset an existing
account.

Log in at the admin dashboard (served by the proxy on the same host) with
those credentials.

## Security considerations

- **Secrets live only in `.env`** (or your secrets manager). `.env` is
  git-ignored; never commit it. `.env.example` contains placeholders only.
- The JWT secret must be a freshly generated 96-byte Base64 value per
  deployment.
- Set `APP_COOKIE_SECURE=true` when serving over HTTPS, and configure
  `APP_SECURITY_COOKIE_DOMAIN` for cross-site (detached) deployments.
- Refresh tokens are stored server-side and rotated; logout revokes them. Only
  **one refresh token per user** is kept: logging in on a second device
  invalidates the first device's refresh session (and the first device will be
  asked to log in again when its access token expires). Deactivating an account
  revokes its refresh tokens and rejects already-issued JWTs immediately.
- The OAuth2 authorization-request cookie is **HMAC-signed JSON** keyed with the
  JWT signing secret (no Java native deserialization). The bundled proxy routes
  `/oauth2/**` to the backend, so keep the backend port private: only the proxy
  should be publicly reachable. Frontend runtime config carries boolean flags
  and provider ids only — never issuer URLs or credentials.
- Login, registration and guest-login are rate-limited per client IP (default
  120 requests / 5 minutes, env-tunable). `/auth/refresh-token` is deliberately
  exempt: every SPA page load probes it, it only consumes a server-issued
  random token, and the one-active-token policy already bounds its impact.
  Only nginx-appended proxy hops are trusted for client-IP resolution — client-
  supplied `X-Forwarded-For` / `CF-Connecting-IP` values cannot select a
  fresh bucket. Behind Docker NAT this is a per-host bucket by design.
- Analytics provider credentials (Umami/GA4) are encrypted at rest with
  AES-256-GCM using `ANALYTICS_ENCRYPTION_KEY`.
- The backend fails fast on startup if required secrets are missing rather
  than falling back to insecure defaults.
- The example stack is intended for evaluation and self-hosting behind your
  own TLS-terminating proxy for production use. Put real HTTPS in front of
  the proxy port before exposing it to the internet.
- **Actuator is internal-only** in the bundled deployment: the reverse proxy
  routes only `/api/` to the backend, so `/actuator/*` is reachable from
  inside the Docker network (health checks) but not from the internet. If
  you expose the backend port directly or customise the proxy, protect
  `/actuator/prometheus` (metrics) at your outer proxy.
- **Token storage:** the admin SPA keeps the short-lived access token in
  web storage (localStorage; sessionStorage for guest sessions) and relies
  on the HttpOnly refresh-token cookie for session continuity. The refresh
  token is rotated server-side and revoked on logout. This is the standard
  SPA tradeoff: an XSS vulnerability could read the access token, which is
  why its lifetime is short (1 hour by default) while the revocable refresh
  token lives in an HttpOnly cookie.
- **Database migrations** are managed by Flyway. Migration checksum
  validation is deliberately disabled (`validate-on-migrate=false`) to avoid
  false checksum mismatches caused by line-ending differences between
  development platforms and the container build; treat edits to
  already-applied migration files as forbidden, and prefer new migrations.
  Note: Flyway is the only schema writer - keep
  `SPRING_JPA_HIBERNATE_DDL_AUTO=none` (the image default, and what the
  example stack sets). `update` would let Hibernate alter tables behind
  Flyway's back and drift the schema from the migrations.

## Backup and restore

- **User backups:** authenticated users can download a full account backup
  and restore from a backup file through the dashboard.
- **Admin backups:** administrators can manage account backups centrally.
- **Database volume:** the example compose persists MySQL data in the
  `forkmyfolio_mysql_data` named volume. Include this volume in your own
  host-level backup routine (e.g. scheduled `mysqldump` of the container).

## Development setup

```bash
# backend (from backend/)
mvn spring-boot:run          # requires configured MySQL/Redis, see application.properties

# admin frontend (from frontend-admin/)
npm ci
npm run dev                  # Vite dev server
npm run test:unit            # Vitest unit tests
npm run build                # production build to dist/

# public frontend (from frontend-public/)
npm ci
npm run dev                  # Nuxt dev server
npm test                     # Vitest
npm run build                # SSR build to .output/
```

The backend test suite includes unit tests and Docker/Testcontainers-based
MySQL integration tests (`*IntegrationTest`); the integration tests require
a working Docker daemon.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Security issues: see
[SECURITY.md](SECURITY.md) — please do not open public issues for
vulnerabilities.

## Known limitations

- The example compose targets HTTP on a single port; production deployments
  should terminate TLS in front of it.
- User/administration guides are not yet written; the root README and the
  documents in `docs/` are the current documentation set.
- Bundled fonts (Font Awesome 6, Lato, Montserrat) ship in the backend for
  PDF generation; their licenses are documented in
  [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) and
  `backend/src/main/resources/fonts/LICENSE-NOTICE.md`.

## Troubleshooting

- **Port already in use** — the stack publishes one port (default 8089).
  Set `FMF_HOST_PORT` in `.env` to a free port and restart.
- **Proxy container exits immediately** — the proxy validates its
  configuration at startup and aborts on invalid settings. Check
  `docker logs <project>-proxy-1`: usually a missing `UPSTREAM_*` variable
  or an invalid `PROXY_MODE` (must be `same-host` or `detached`).
- **Backend unhealthy on first start** — first startup applies all Flyway
  migrations and initialises initial data; this can take a couple of
  minutes. `docker compose logs app` shows migration progress. The
  healthcheck allows a 60 s start period with 5 retries.
- **Backend fails fast at startup with a missing-secret error** — required
  variables (`JWT_SECRET_KEY`, `ADMIN_PASSWORD`, `DB_APP_PASSWORD`,
  `DB_PASSWORD`, `ANALYTICS_ENCRYPTION_KEY`, `DB_USERNAME`) must be set in
  `.env`; the application refuses to start with insecure defaults.
- **`413 Request Entity Too Large` on backup restore** — the proxy's
  default upload ceiling is 25 MB (`CLIENT_MAX_BODY_SIZE`); raise it in the
  proxy service environment for larger backups.
- **Cannot log in as admin after deployment** — `ADMIN_PASSWORD` is applied
  **once**, when the initial admin is seeded. If an admin already exists, change
  the password in the admin UI (or reset the account deliberately); editing
  `.env` alone will not reset it.

## Upgrading

1. Pull the new version of the repository (or your fork).
2. Review the release notes for new `.env` variables; add them to your
   `.env` (required variables fail fast if missing).
3. Rebuild and restart: `docker compose -f docker-compose.example.yml up -d --build`.
4. Database schema changes apply automatically on backend startup via
   Flyway; the MySQL data volume (`forkmyfolio_mysql_data`) is preserved.
   Back up that volume (or run an in-app account backup) before upgrading.

## License & attribution

ForkMyFolio is released under the [MIT licence](LICENSE) —
Copyright (c) 2026 NemesisNet. See [ATTRIBUTION.md](ATTRIBUTION.md) for
project attribution (including what the MIT licence actually requires
versus the author's courtesy request) and
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for third-party component
licences.
