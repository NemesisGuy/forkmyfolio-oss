# ForkMyFolio — Feature List

**Task:** D1 — feature list for the entire system (what the product does today).
**Snapshot:** v1.4.8.3 feature set; documentation corrected against the
code on 2026-12-11 (behaviour claims verified against source). Earlier
snapshot: 2026-11-26 (v1.2.11).

ForkMyFolio is a self-hosted, multi-user portfolio platform. Each user builds
a portfolio (profile, experience, projects, additional projects, skills,
qualifications, testimonials) and publishes it as a public website addressed
by a personal slug. Administrators manage accounts, content and platform
settings for the whole installation.

---

## 1. Accounts & authentication

- **Local registration** — email + password with mandatory terms-of-service
  acceptance (timestamp and terms version recorded on the account).
- **Login / logout** — stateless JWT **access token** plus an **httpOnly
  refresh-token cookie** with rotation: every refresh issues a new refresh
  token and invalidates the old one.
- **Social login (OAuth2 / OIDC, opt-in)** — the stack ships the full
  provider-neutral path, disabled by default. The API stashes the authorization
  request in a short-lived signed cookie, links or creates the account on
  callback, and issues a JWT + HttpOnly refresh cookie. The bundled nginx proxy
  routes `/oauth2/**` to the backend (the SPA's `/oauth2/redirect` callback view
  is served by the frontend in same-host mode). Enable the SPA button with
  `VITE_SOCIAL_LOGIN_ENABLED=true` and `VITE_SOCIAL_PROVIDERS=keycloak`; it
  renders a vendor-neutral "Sign in with SSO" alternative only on /login and /register (never in the public-site navbar). The
  provider's client id/secret and issuer URI are configured only in `.env`
  — never in a frontend build. The SPA currently surfaces only the `keycloak`
  provider id; Google and GitHub registrations remain backend-only UI-wise.
  The same email address can afterwards use either its password **or** SSO
  interchangeably: on first SSO sign-in the existing local account is linked
  by email (password, roles, slug and all data preserved), and "Use a
  different account" (`prompt=login`) forces the identity provider to ask for
  credentials again. A sticky-logout marker prevents the SPA from silently
  re-authenticating a user who just logged out. (Identity providers such as
  Google/GitHub are configured **in Keycloak itself**; the app only talks to
  the realm.)
- **Password change** — authenticated users can change their own password
  (`password_last_changed_at` is tracked).
- **Admin password reset** — an administrator can reset any user's password.
  The reset updates `password_last_changed_at`; it does **not** trigger the
  force-password-change screen (only a freshly seeded admin with a null
  timestamp is forced to change it on first login).
- **Re-authentication for sensitive operations** — before exporting or
  restoring a backup the current password is re-verified and a short-lived
  **backup token** is issued (`POST /api/v1/auth/verify-password`).
- **Password visibility toggle** in the backup password-verification modal.
- **Rate limiting** — a Bucket4j-based filter throttles public portfolio,
  analytics and download traffic, plus (since v1.2.11) the unauthenticated
  `/auth/login`, `/register` and `/guest-login` endpoints with a per-client-IP
  budget (default 120 per 5 minutes, env-tunable). Every bucket (auth,
  guest/authenticated general, download, analytics) is env-configurable via
  `APP_RATELIMIT_*` capacity/refill/period variables with unchanged defaults
  (see `.env.example`). `/refresh-token` is exempt
  (every SPA page load probes it; it only consumes a server-issued random
  token). Client-supplied forwarding headers cannot be used to choose a fresh
  bucket.
- **Deactivation kills sessions** — deactivating a user revokes all refresh
  tokens and rejects existing JWTs (including guest JWTs carrying that owner).

## 2. Roles & access control

| Role | Scope |
|---|---|
| `ADMIN` | Full platform administration (`/admin/*` SPA routes, `/api/v1/admin/**`). |
| `USER` | Owns one portfolio; all `/api/v1/me/**` and `/api/v1/management/**` data. |
| `GUEST` | **Read-only**, time-limited JWT derived from a guest pass (see §7). Never stored on the account — it exists only inside the token. |

- Route-level enforcement in Spring Security (`hasRole` matchers) plus
  method-level `@PreAuthorize` on controllers; ownership checks live in the
  service layer.
- Guest JWTs may **read** `/api/v1/me/**` but every mutating method requires
  `USER`/`ADMIN`, so a guest pass can never write to the owner's portfolio.

## 3. Portfolio content management

All of the following are owned by the signed-in user and managed from the
`/:slug/manage/*` dashboard (Vue 3 SPA):

- **Public profile** — headline, summary, public email, location, website /
  LinkedIn / GitHub URLs, resume URL + preview image, cover-letter template,
  avatar. Three independent visibility switches:
  - `visible` — portfolio enabled at all,
  - `is_public` — reachable by anonymous visitors at `/:slug`,
  - `search_indexable` — opt-in to appearing in sitemaps/search engines
    (default **off**; a global install-level switch always wins).
- **Experience** — job title, company (name/URL/logo), location +
  location type (`REMOTE`/`ON_SITE`/`HYBRID`), employment type
  (`FULL_TIME`, `PART_TIME`, `CONTRACT`, `FREELANCE`, `INTERNSHIP`,
  `APPRENTICESHIP`), start/end dates, description, achievements, manual
  ordering (with position-0 auto-chronological fallback), skill tagging.
- **Projects** — title, description, repo/live URLs, **blog post/article
  (write-up) URL**, image, media URL, manual ordering, visibility,
  structured **key features** list (ordered bullets), skill tagging, plus
  optional attribute groups: **lifecycle** (status Planned/Ongoing/
  Prototype/Beta/Completed/Archived, started/ended dates with derived
  duration), **ownership & licensing** (Personal/Employer/Client/
  Community; license type + URL), **scale & quality** (active users, test
  count, coverage %, performance note) and an **architecture note** —
  shown as a Project facts grid on detail pages, status badges on cards,
  and in exports. The image URL may list several comma-separated images:
  the detail page renders them as a carousel, list thumbnails and OG
  cards use the first. Clicking the hero/media opens a clean fullscreen
  lightbox (images, carousel navigation, or the embedded video) with no
  overlay chrome.
- **Additional Projects** — a lightweight overflow list (name, one-line
  summary, tech stack, live/repo links, ordering, `visible` flag) for when an
  owner has more projects than fit as full cards. Managed via
  `/api/v1/me/additional-projects`; rendered compactly in Brief/Full exports
  (gated on the projects presentation section) and under "More projects" on
  the public projects page; included in backups additively.
- **Skills** — the user picks from the platform catalogue (§4) and can
  override proficiency level and write a personal description per picked
  skill.
- **Qualifications** — qualification + institution (name/URL/logo), field of
  study, level (11 values from `HIGH_SCHOOL` to `DOCTORATE`), start/completion
  year (ongoing study supported), grade, credential URL, ordering.
- **Testimonials** — quote, author name, author title, ordering/visibility.
- **Section visibility settings** — per-section on/off switches and theme
  (`portfolio.theme` and `portfolio.*.show` keys) that drive both the public
  site and exports. Display Settings also carries the **Cover Letter** switch
  (`export.coverletter.public` — the same setting as Export Settings): when
  on (and letter text exists) a "View Cover Letter" button appears on the
  public portfolio and visitor downloads include the letter. All switches on
  this page share one manual-save form: any pending change enables
  **Save Settings**, and one save persists everything together.

## 4. Skills catalogue (platform-wide)

- One curated, installation-wide **skills catalogue** served by
  `GET /api/v1/skills` (authenticated users only): name, category, default
  proficiency level, description and a Font Awesome icon per skill.
- Seeded and kept current by `SkillDataLoader`, which **upserts** the JSON
  catalogue at startup by name (case-insensitive): inserts new skills,
  refreshes category/description/icon/level on existing ones, and never
  touches user-owned fields (uuid, visibility, per-user rows) or deletes
  anything.
- Users attach catalogue skills to their portfolio, to individual experiences
  and to projects (many-to-many join tables), which powers grouped skill
  display and PDF/Markdown rendering.

## 5. Public portfolio website (Nuxt 4 SSR)

Public pages served for every published slug:

- **Home** — hero/summary, contact links, resume download, and a
  **View Cover Letter** modal button (only when the owner has letter text
  *and* enabled `export.coverletter.public`; fail-closed).
- **Projects** list + **project detail** page, plus the compact
  **Additional Projects** ("More projects") list when entries are visible.
- **Skills** (grouped by category with icons), **Experience**,
  **Qualifications**, **Testimonials**.
- **Contact form** — visitors send a message that lands in the owner's inbox
  (§8).
- **SEO** — per-page metadata, `robots.txt`, generated `sitemap.xml` (built
  from the public-portfolio list, filtered by `search_indexable`), HTTP SEO
  headers middleware, and per-user `noindex` honoured from the payload.
- **Anonymous access rules** — private or hidden content returns 404 to
  visitors; owners always see their own content.

## 6. Exports & downloads

Any visitor (public mode) or the owner (full mode) can download the
portfolio:

- **PDF** — server-rendered with a selectable template. Eight templates ship
  today: `modern`, `elegance`, `classic`, `metro-light`, `executive`,
  `modern-minimal`, `technical`, `business-card`. (Legacy `metro-dark`
  preferences are transparently aliased to `metro-light`.)
- **Markdown** — GitHub-friendly `.md` export of the whole portfolio.
- **vCard** — contact card (`.vcf`) generated from the profile.
- **Cover letter** — exportable as its own PDF or merged into the portfolio
  PDF (`export.coverletter.mode`: `OFF` / `IN_PDF` / `SEPARATE`). The
  `export.coverletter.public` switch only allows the **merged** (`IN_PDF`)
  cover letter in visitor downloads; the **separate** cover-letter PDF is
  owner-only (404 to visitors) and is not counted as a visitor download.
- **Export shaping** — `export.mode` (`FULL` / `BRIEF`) and per-section
  `export.section.*` toggles control how much detail the document contains.
- **Multi-format presentations** — owners can configure three independent
  presentations of the same profile — **Website**, **Brief CV** and
  **Full CV** (`PresentationFormat`, distinct from the legacy `export.mode`)
  — via `GET/PUT /api/v1/me/presentation`: per-format section visibility and
  ordering, plus **tri-state per-item visibility**
  (`INCLUDE` / `EXCLUDE` / `INHERIT`) over experience, projects, skills,
  qualifications and testimonials, shown in a labelled matrix (real item
  names/descriptions, every owned item listed). A **real preview** renders
  through the actual export pipeline — including unsaved drafts
  (`POST /api/v1/me/presentation/preview/{brief,full}`) — for PDF and
  Markdown. Additional Projects render compactly in Brief/Full when the
  projects section is included and each entry is `visible`. **PUBLIC
  (visitor) exports always ignore the owner's presentation configuration**
  and mirror the public site; OWNER exports honour it.
- **Visibility contract** — `PUBLIC` exports mirror exactly what the public
  site shows; `OWNER` exports include hidden/preview sections. Downloads are
  counted as visitor statistics.

## 7. Guest access (guest passes)

- Owners mint **time-limited guest passes** (label + expiry) from the
  dashboard; each pass has a single secret token.
- A visitor exchanges the token at `/guest-access` for a **read-only guest
  JWT** scoped to the owner's account. Guests may call `GET /api/v1/me` and
  other explicitly guest-permitted reads, but management controllers
  (`/me/projects`, `/me/experiences`, guest-pass management, etc.) carry
  `hasRole('USER')` and return 403 — so a guest does **not** get free access to
  the whole owner dashboard.
- Owners can list and revoke passes; guests can never see or manage them.

## 8. Contact & messaging

- **Public contact form** — anyone can message a portfolio owner
  (`POST /api/v1/portfolios/:slug/contact-messages`, rate-limited, counted as
  a visitor stat). Message priority defaults to `MEDIUM`.
- **Owner inbox** — list, mark read/replied/archived, set priority
  (`HIGH`/`MEDIUM`/`LOW`), delete.
- **Admin view** — administrators can read every message in the installation
  and delete any of them.

## 9. Job application tracker

- Per-user tracker for job applications with a **13-state pipeline**:
  `INTERESTED → PREPARING → DRAFT → APPLIED → ACKNOWLEDGED →
  INTERVIEW_SCHEDULED → INTERVIEW_COMPLETED → TECHNICAL_ASSESSMENT → OFFER`
  plus outcomes `REJECTED`, `WITHDRAWN`, `NO_RESPONSE`, `ARCHIVED` (two
  legacy values, `INTERVIEWING` and `ACCEPTED`, are retained for old
  records — 15 enum values in total).
- Rich application fields: job/company/location, type, work arrangement,
  application URL, resume version used, job description, discovered/deadline/
  follow-up/interview/assessment dates, recruiter contact, salary
  range/currency/period, applied-at and status-change timestamps.
- **Notes** — append-only dated notes per application.
- **Create in any status** — new applications can be created directly in any
  pipeline status (not just Draft) with an applied date; the backend defaults
  `appliedAt` sensibly (discovered date at start-of-day, else now) for
  applied-or-later statuses when none is given — on create AND on status
  transitions alike (aligned 2026-12-13). The Applied date field is
  date-only.
- **Filtering & views** — search by company/job title; status filter with an
  explicit **All** chip (plus per-status chips with counts and a Status
  dropdown), employment-type and work-arrangement filters, a "Show archived"
  switch (archived entries are hidden from the unfiltered view by default),
  sorting by status-change/created/applied/follow-up/deadline, and
  **Reset filters**. Two views share the same filtered set: card **Grid** and
  a Kanban **Board** with drag-and-drop status changes (optimistic, with
  revert-on-failure). **Export CSV** downloads exactly the current filtered
  selection. A dashboard due-widget surfaces deadlines/follow-ups that need
  attention.

## 10. Announcements

- Administrators compose announcements targeted at `ADMIN`, `USER`, or all
  users (no target role), and broadcast them platform-wide.
- Signed-in users see announcements for their role and mark them read
  (read receipts are stored per user); admins can list and delete
  announcements.

## 11. Settings & theming

- **Global settings** (administrator-managed key/value rows) define platform
  defaults: theme, section visibility, export mode, cover-letter behaviour,
  default PDF template, etc.
- **Per-user overrides** — users customise their own effective settings from
  `/:slug/manage/settings/*` (display, PDF, export pages); effective settings
  = global default + user override.
- **Public settings API** — the public site and exporters read only the
  boolean flags they need (never credentials).
- **PDF template catalogue** exposed at `GET /api/v1/settings/pdf-templates`
  so both frontends offer the live list of templates.

## 12. Web analytics

- **Provider integration** for **Umami** and **Google Analytics 4**: global
  configuration (admin) plus a per-user mode — `INHERIT` (use the platform
  config), `OWN` (personal config) or `DISABLED`.
- API keys are stored **encrypted at rest** (AES-256-GCM, only last 4 digits
  kept in clear for identification); Umami website ID / base URL and the GA4
  measurement ID are public-by-design tracking values.
- **Public tracking config** endpoint serves script URL + public website id
  to portfolio pages (unknown/private slugs are concealed as 404). The
  tracker is injected on every public surface — Nuxt portfolio pages
  (SSR), the landing page (platform config endpoint), and SPA-served
  public pages (router-injected) — with `data-host-url` pinned to the
  configured instance origin so collection always lands on the intended
  Umami instance regardless of tracker build. Soft (client-side)
  navigation within a portfolio is tracked automatically by the Umami
  script's history patching; cross-owner soft navigation keeps the first
  owner's website attributed until a full page load.
- **Connection test** for the effective configuration, and an **analytics
  dashboard** for the owner: summary, pageviews/sessions over time, and
  ranked metrics (pages, referrers, countries, browsers, devices, events).
- GA4 *reporting* is deliberately deferred (graceful 503) — tracking works,
  reporting is Umami-only today.

## 13. Visitor statistics

- Atomic, race-safe counters (`INSERT … ON DUPLICATE KEY UPDATE`) keyed by
  stat type + reference id for: total visits, portfolio views, project views,
  per-section views (projects/skills/experience/qualifications/testimonials),
  contact-form submissions, PDF / Markdown / vCard downloads, and
  login/logout success & failure.
- Owners see analytics for their own portfolio; administrators see
  installation-wide statistics on the admin stats page.

## 14. Backup & restore

- **User backup** — download a versioned JSON file containing all of the
  user's portfolio data (requires password re-verification → backup token).
- **User restore** — upload a user backup to restore that portfolio.
  Destructive: replaces the user's existing data after validation.
- **System backup (admin)** — download one versioned JSON of *all* data.
- **System restore (admin)** — restore the entire installation from a system
  backup (wipes existing data first), or restore a **single user** from a
  user-format backup.
- **Wipe (admin)** — delete all users, portfolios and skills (extreme
  caution; separate confirmed endpoint).
- Backups are validated before restore (schema/version checks).
- **Scope** — a backup carries the portfolio domains: profile, projects,
  additional projects, skills (user picks and, in system backups, the global
  catalogue), experiences, testimonials, qualifications, effective settings,
  presentation configuration, **job applications (with notes), inbox contact
  messages, guest passes and the per-user analytics configuration**; system
  backups additionally carry **announcements and visitor-statistics
  counters**. All blocks are additive: legacy backup files without them
  restore cleanly and leave the corresponding current data untouched.
  Deliberately **never** carried: refresh tokens (restore forces re-login)
  and announcement read receipts (announcements reappear unread). Global
  settings rows are not wiped by system restore and ride along untouched.
  Password hashes are restored verbatim (never re-encoded) and guest-pass
  tokens ride in plaintext, so backup files are **plaintext JSON containing
  credential material — handle them as secrets**.
  Every destructive admin operation (system download, system restore,
  single-user restore, wipe) requires password re-verification (backup
  token); there is no admin-role-only path around it.

## 15. Administration console

`/admin/*` in the Vue SPA (`requiresAdmin` guard):

- **Dashboard** — platform overview.
- **Users** — paginated list, create, edit (including a validated email
  change with duplicate guard), reset password, deactivate (soft delete),
  **restore** a soft-deleted user, and **hard delete** a user permanently.
- **Messages** — all contact messages across users; delete any.
- **Settings** — global application settings (bulk update).
- **PDF settings** — platform default PDF template.
- **Statistics** — installation-wide visitor statistics.
- **System backup** — create/restore backups, wipe data (§14).
- **Announcements** — compose/broadcast/list/delete (§10).
- **Analytics** — global analytics provider configuration (§12).

## 16. Policies & compliance

- Publicly served **Terms of Service** and **Privacy Policy**
  (`GET /api/v1/policies/terms`, `/api/v1/policies/privacy`) shown during
  registration and linkable from the site.
- Terms acceptance is recorded per user (timestamp + version).
- `SECURITY.md` / `CONTRIBUTING.md` / `LICENSE` + `THIRD_PARTY_NOTICES.md`
  ship with the repository.

## 17. Platform & infrastructure

- **Backend** — Spring Boot (Java 21) REST API under `/api/v1` and an actuator
  health endpoint (internal-only through the bundled proxy). OpenAPI/Swagger
  endpoints are `permitAll` at the backend but are **not routed by the bundled
  nginx proxy** — reach them only on a deliberately exposed backend port.
- **Databases** — MySQL 8 with **Flyway** migrations (`V1`–`V16` plus `V4_1`,
  additive and idempotent where possible); **Redis 7** hosts the
  `publicPortfolios` cache **and** the owner-read DTO caches
  (`OwnerReadCache`: projects, skills, settings, global settings — DTO lists
  keyed by user UUID, evicted on every mutation including backup restore).
  Keeping owner reads in shared Redis DTO form means any number of backend
  replicas behind one Redis/DB cluster serve consistent data — no
  per-instance cache state. Flyway is the **only** schema writer
  (`SPRING_JPA_HIBERNATE_DDL_AUTO=none` in the image default, the example
  stack and `.env.example` — aligned after the 2026-12-11 audit found the
  example/stacks overriding it to `update`, which lets Hibernate drift the
  schema away from migrations). Flyway checksum validation stays off
  (accepted trade-off for pre-`.gitattributes` line-ending history; never
  edit an applied migration).
- **Two frontends and a proxy** — Vue 3 admin SPA and Nuxt 4 SSR public site,
  both behind a single nginx reverse proxy (same-host or detached mode,
  configuration validated at container start).
- **Docker Compose** deployment for the whole stack; `.env.example` documents
  every required variable.
- **CORS** configurable per environment; **load-tests** folder holds stress
  and visibility-regression scripts.

---

*Companion document: [`DIAGRAMS.md`](DIAGRAMS.md) — feature map, key user
flows, auth/export flows and the full entity-relationship diagram.*
