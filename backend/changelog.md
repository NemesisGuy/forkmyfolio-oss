# Changelog

All notable changes to this project will be documented in this file.

## [1.4.8.23] - 2027-01-02

### 🐛 Fixes

- **Brief shows highlighted projects in FULL detail (§27r).** Brief
  now means selection only (featured shortlist); the render-detail
  trimming that dropped descriptions and capped bullets at three no
  longer applies by default. The presentation.brief.mode detail
  setting defaults to FULL (Flyway V24 migrates existing seeded rows;
  explicit per-user BRIEF overrides still trim). Full CV unchanged.

## [1.4.8.22] - 2027-01-02

### ✨ Features

- **Visitor download version + owner anytime downloads (§27q).** New
  per-user setting `export.mode.public` (FULL default) chooses what
  guests receive from the public homepage buttons — set it to BRIEF
  and visitors get your short Brief CV (featured shortlist + see-more;
  missing/malformed fails safe to FULL, hidden content still never
  leaks). Owners can download either saved version any time:
  owner-only `/{slug}/presentation/{BRIEF|FULL}/pdf|markdown`
  endpoints (indistinguishable 404 for non-owners), explicit
  Brief/Full buttons on Data & Exports, and owner homepage downloads
  now honour `export.mode` + the saved Brief presentation context.
  Previously every download path generated FULL/public, so Brief
  settings appeared to do nothing.

## [1.4.8.20] - 2027-01-01

### ✨ Features

- **Brief CV featured shortlist + "See more projects" (§27o).** The
  BRIEF presentation format now defaults its Projects section to the
  owner's featured projects (max 6, existing display order); explicit
  per-item Brief matrix Include/Exclude still wins over the default.
  Excluded *public* projects render as **"See more projects (N)"**
  linking to the absolute `/{slug}/projects` URL (clickable in
  forwarded PDFs) in every PDF template and in Markdown. FULL format
  and public downloads are unchanged; 0 featured omits the section
  and the link cleanly. The absolute base is per-environment config
  (`APP_PUBLIC_BASE_URL`, empty = no link). Presentation item
  visibility is now grouped by category (Experience, Projects,
  Skills, Qualifications, Testimonials).

## [1.4.8.19] - 2026-12-17

### ⚡ Performance

- **Nuxt HTML edge cache for public pages (§27n follow-up).** SSR
  rendering is single-threaded and ceilings at ~19 req/s for a
  31-project page on staging regardless of container CPU. Release
  builds now enable Nitro route-rule SWR caching (landing 300s,
  slug pages 60s) via `--build-arg NUXT_HTML_CACHE=on` (DEV/e2e
  builds omit it and always render fresh). Cached pages serve in
  ~5–25ms; measured 788 req/s sustained on DEV at 20 workers.
  Edits become visible within the TTL (public SSR is
  auth-independent, so shared caching is safe).

## [1.4.8.18] - 2026-12-17

### ⚡ Performance

- **Guest download bucket resized (§27n follow-up).** 100/hour →
  **400 per 10 minutes** per (visitor IP, slug), refill period switched
  from hours to minutes (auth downloads stay 100/60min). Sized so
  legitimate bursts and benchmarks aren't walled instantly while
  still bounding render abuse; cached PDF HITs cost ~nothing.
  (Also fixes a stale `@Value` default that had kept the effective
  guest budget at 50 despite the v1.4.8.17 constant raise.)

## [1.4.8.17] - 2026-12-17

### 🐛 Fixes

- **Per-visitor rate-limit buckets behind the Cloudflare Tunnel
  (§27n).** Client-IP resolution previously took the last
  X-Forwarded-For entry — behind cloudflared + the bundled nginx
  that is the tunnel container's IP, identical for every visitor, so
  all anonymous traffic shared one bucket (and downloads shared
  50/hour per portfolio across *all* visitors). Guest buckets now
  resolve the real visitor IP: `CF-Connecting-IP` from the trusted
  proxy peer first, else the rightmost untrusted XFF hop (forged
  left entries ignored). Credential (auth) routes keep the strict
  last-entry rule. Guest download budget raised 50 → 100/hour
  (rendered PDFs are cached since v1.4.8.16, so marginal cost ≈ 0).

## [1.4.8.16] - 2026-12-17

### ⚡ Performance

- **Cache-stampede single-flight (§27m).** The public portfolio
  read-through cache (Redis, serialized JSON) now guards cold keys with
  a Redis lock: on a MISS exactly one request assembles + populates,
  contenders poll for the winner's value (25 × 100ms) and only fall
  back to assembling on timeout. Lua compare-and-delete release,
  5s lock TTL, and a failure cooldown so a Redis outage degrades to
  the previous direct-assembly behavior with no added latency.
- **Public PDF caching (§27m).** Visitor PDF downloads (the heaviest
  per-request work: ~0.5–2s render) are cached in Redis under a
  content-hash key derived from the already-cached public portfolio
  JSON — any content edit evicts that JSON and re-keys the PDF
  automatically. 10-minute TTL backstops template/cover-letter
  setting changes (not in the public payload). Owner requests always
  BYPASS and render fresh. Both paths report `X-Cache: HIT/MISS/BYPASS`.

## [1.4.8.15] - 2026-12-16

### ✨ Features

- **Normalized project images (Flyway V22).** Hero images are now a proper
  one-to-many child table (`project_images`, ordered) instead of
  comma-joined URLs crammed into the old VARCHAR(255) `image_url`
  (≈3 URLs max). Existing values are backfilled by splitting on
  comma/semicolon/newline; `image_url` is widened to 4096 and kept as a
  joined compatibility shadow so older builds/backups keep working.
  The API exposes the authoritative ordered `images[]` (each URL
  validated individually, max 50); legacy `imageUrl`-only payloads and
  old backups still parse into the list, and an explicit empty list
  clears all images. The admin form edits images as one-URL-per-line.
- **Per-user carousel autoplay (§27l, Flyway V23).** New Display
  Settings switch (“Project Image Carousel”, default off/opt-in,
  auto-save like the indexing toggle) stored on the profile and exposed
  in the public payload. When on, multi-image hero carousels
  auto-rotate every 4s and lightboxes start playing on open.
- **Play/pause + prev/next controls** on the hero carousel and in the
  fullscreen lightbox (both frontends), with hover-to-pause on the
  hero and timers that reset on manual navigation.

## [1.4.8.14] - 2026-12-16

### 🐛 Fixes

- **List/detail polish (§27k).** Excerpts on project cards and the
  “More projects” list now clamp at word boundaries (whitespace-
  collapsing `truncateWords`) instead of cutting mid-word. Completed/
  Archived projects without an end date show the start month only —
  no more misleading “– Present (7 months)” on finished work.
  The “More projects” section now spans the full grid width (was a
  narrow centred 900px column), and structured key features on detail
  pages are full-width left-aligned (was a 720px centred column that
  read as a layout bug).

## [1.4.8.13] - 2026-12-16

### 🐛 Fixes

- **Project saves silently lost (null-trim crash, §27i).** The project
  form's empty-field omission helper called `.trim()` on fields the API
  returns as `null` (unset attributes), throwing a TypeError before the
  save payload was emitted — no request fired, no success message, edits
  silently discarded (hit architectural-styles saves on staging; affected
  every project with any unset attribute field). Helpers are now
  null-safe in both project forms. Regression pins: modal null-fields
  save (unit), backend PUT round-trip (integration), and a Playwright
  spec driving tick → save → success → reopen.
- **Sitemap/origin correctness (§27j).** sitemap.xml now lists every
  public section page per profile (projects/skills/experience/
  testimonials/qualifications/contact) — previously only profile roots,
  which left /<slug>/projects undiscovered by Google for months while
  other sections were indexed via links. Absolute URLs (sitemap,
  robots, og:url, JSON-LD) now prefer the configured
  `NUXT_PUBLIC_SITE_URL` origin over forwarded headers: the inner proxy
  rewrote X-Forwarded-Proto to its internal `http` scheme, so prod
  advertised http:// URLs on an https site. Proxy templates now pass the
  incoming forwarded proto through instead of clobbering it.

## [1.4.8.12] - 2026-12-15

### ✨ Features

- **Architectural styles on projects (Flyway V21).** Multi-valued style
  classification — Monolith, Modular monolith, Microservices, Distributed
  systems, Layered, Clean/Hexagonal architecture, Event-driven, Async,
  Real-time, Serverless, Service-oriented, Client-server, Kubernetes —
  deliberately distinct from the tech-stack skills. Tick all that apply in
  both project forms; detail pages show them in the Architecture facts row
  (styles + optional note), exports and backups carry them.

## [1.4.8.11] - 2026-12-15

### ✨ Features

- **Featured-project curation (Flyway V20).** Mark projects featured and
  the public projects page shows those as full cards while the rest
  collapse into the compact “More projects” link list (with status badges
  and facts) — the brief-style shortlist for portfolios with 30+ projects.
  No featured projects = every project a card (legacy behaviour). Also
  closes the SPA parity gap: the SPA projects page now renders the
  Additional Projects list too. Dropdown menus on both frontends get the
  stronger 20px backdrop blur.

### 🐛 Fixes

- **Project save 400 on staging (empty-string enums).** The project form
  sent `""` for unset status/license/ownership/date fields, which Jackson
  rejected for enum/date targets (“Malformed request body”) — editing any
  project without attributes failed to save. Backend now treats empty
  strings as null for object/enum/date fields, and the form omits empty
  optionals entirely.
- **Project facts grid redesign.** The facts block shrink-wrapped into a
  narrow centred column and wrapped values mid-token. It is now a
  full-width, left-aligned label-over-value grid like the rest of the
  frontend.

## [1.4.8.10] - 2026-12-15

### ✨ Features

- **Blog post / article link on projects (`blogPostUrl`, Flyway V18).**
  Owners can attach a write-up link to full projects AND additional
  projects; visitors get a “Read the Write-up” button on project detail
  pages (Nuxt + SPA) and a “Write-up” link in the Additional Projects
  list; PDF/Markdown exports include it; backups round-trip it.
- **Clean fullscreen media lightbox.** Clicking a project hero (single
  image, carousel, image media, or the expand button on video embeds)
  opens a minimal fullscreen viewer — media only, no gradient overlay —
  with arrows/counter for multi-image sets, Esc/backdrop close.
- **Project attribute groups (Flyway V19, all optional).** Lifecycle
  (status: Planned/Ongoing/Prototype/Beta/Completed/Archived + started/
  ended dates with derived duration), Ownership & licensing (ownership
  type, license type + URL), Scale & quality (active users, test count,
  coverage %, performance note) and an architecture note — on full
  projects and additional projects alike. Shown as a Project facts grid
  on detail pages, status badges on cards, and in PDF/Markdown exports
  and backups. A project in Prototype needs none of them to publish.

## [1.4.8.9] - 2026-12-15

### ✨ Features

- **Multi-image project heroes (carousel).** A project's `imageUrl` may now
  carry several comma-separated image URLs: the project detail page (Nuxt
  and SPA) renders a carousel with controls/dots/counter, list thumbnails
  and OG cards use the first image. Previously the whole string was used as
  one URL and rendered a blank banner (found by the profile-population
  agent, §27e).

### 🐛 Fixes

- **Skill typeahead keyboard activation.** Suggestion buttons listened only
  to `mousedown`, so keyboard activation (Tab + Enter/Space) did nothing;
  they now also handle `click` (mousedown kept only as a blur guard).
  Enter-in-input appending to an existing selection is pinned by tests.

## [1.4.8.8] - 2026-12-15

### ✨ Features

- **Structured company feedback on job applications.** Notes now carry a
  category (`GENERAL` / `FEEDBACK` / `REJECTION` / `INTERVIEW`, Flyway V17).
  The application Details view gains a **Company Feedback** section
  (interview debriefs, rejection reasons, general company feedback with its
  own add-form) separate from everyday Notes, plus an aligned key-dates
  timeline showing every recorded milestone — including “Rejected since …”
  (status-change date). Backup round-trips preserve categories.

## [1.4.8.7] - 2026-12-13

### 🐛 Fixes

- **Applied date no longer stamps “today + now” when marking a role
  Rejected/Applied.** The update path defaulted a missing `appliedAt` to
  the status-change instant, while create defaulted to the discovered
  date — a role discovered 2026-12-10 and marked Rejected on 12-13 showed
  applied `2026-12-13 21:11`. Update now mirrors create (discovered date
  at start-of-day, else now), and the form's Applied date is a date-only
  field (`yyyy-mm-dd`, sent as midnight) like the other date fields.
- **Rate-limit bucket collision fixed.** Analytics requests shared the
  `GEN:` bucket key with general traffic, so whichever request type hit a
  fresh IP first fixed that bucket's budget for both — a tracking-config
  call landing first throttled ALL general traffic from that IP at the
  tiny 30/min analytics budget (“Unable to Load …” failures), and vice
  versa let analytics escape its budget. Analytics now has its own
  `ANA:` namespace.
## [1.4.8.6] - 2026-12-12

### 🐛 Fixes

- **Umami tracking coverage gaps closed (audit §27 follow-up).**
  - The Nuxt tracker tags now pin `data-host-url` to the configured
    instance origin — without it, the modern cloud-built tracker posted
    pageviews to `gateway.umami.is` instead of the configured instance
    (verified live). Collection no longer depends on tracker-build
    defaults.
  - The **landing page** now tracks via a new platform-wide public
    tracking-config endpoint (`GET /api/v1/public/analytics/tracking-config`);
    previously slug-less pages were never counted.
  - **SPA-served public pages** (admin-prefixed slugs, SPA landing) now
    inject the tracker via the router (previously no tracking at all on
    those surfaces).

## [1.4.8.5] - 2026-12-12

### ✨ Features

- **Backups now carry the domains system restore used to wipe.**
  Per-user backups gain additive blocks for **job applications (with
  notes), inbox contact messages, guest passes and the analytics
  configuration**; system backups additionally carry **announcements and
  visitor-statistics counters**. Legacy files without the blocks restore
  exactly as before (those domains simply stay as they were / wiped).
  Refresh tokens remain deliberately excluded (restore forces re-login)
  and announcement read receipts reset to unread. Backup files remain
  plaintext JSON containing credential material (now including guest-pass
  tokens) — handle them as secrets.

### 🔧 Internal / configuration

- **Flyway is the only schema writer again.** The example stack,
  `.env.example` and the Portainer stacks no longer override
  `SPRING_JPA_HIBERNATE_DDL_AUTO` to `update` (dual-writer drift risk
  found in the 2026-12-11 audit); everything ships `none`. Verified:
  full test suite and DEV stack boot clean on the Flyway-only schema.

## [1.4.8.4] - 2026-12-11

### 🐛 Fixes

- **Backup password re-verification now covers every destructive admin
  operation.** Single-user restore and system wipe previously required only
  the ADMIN role; both now require the same short-lived backup token
  (`X-Backup-Token`) as download and system restore. The admin UI acquires
  the token (password prompt) before these actions too.
- **Admin single-user restore no longer 500s.** It passed a detached user
  into the restore transaction, whose lazy collections threw
  `LazyInitializationException` on every real call (mocked tests masked it).
  The managed user is now reloaded inside the restore transaction.
- **Qualification/Testimonial UUIDs survive restore.** Their backup mappers
  wrote the UUID to the DTO but dropped it on the way back, so presentation
  item visibility for those types was silently orphaned after any restore.

### 🔧 Internal

- Maven wrapper (`backend/mvnw`, pinned 3.9.6), `.gitattributes` LF pinning
  for Flyway SQL, frontend package metadata hygiene, Woodpecker CI pipeline
  scaffold (`.woodpecker.yml`; activation on the owner's self-hosted
  Woodpecker/Gitea is tracked as deferred setup).

## [1.4.8.3] - 2026-12-11

### ✨ Features

- **Job Applications: explicit “All” status chip.** The status-chip row now
  starts with an **All** chip showing the count of applications in the
  unfiltered view (archived entries excluded unless “Show archived” is on).
  It is active by default; clicking any status chip filters to that status,
  and clicking **All** returns to the full list. Previously “All” was only
  reachable via the Status dropdown (“All statuses”) or by re-clicking the
  active chip.

## [1.4.8.2] - 2026-12-11

### 🐛 Fixes

- **Display Settings: every toggle now enables Save.** The Cover Letter switch
  auto-saved on flip, so it never lit up the (greyed-out) Save Settings button —
  users had to flip an unrelated section toggle to make Save clickable. The
  cover-letter switch is now part of the same manual-save form as Section
  Visibility: any pending change (sections and/or cover letter) enables Save,
  flipping everything back disables it again, and one Save click persists all
  pending changes together.
- **Job Application card salary spacing.** The salary range and currency ran
  together with no space (`R20 000 - R25 000Zar`) because template whitespace
  between elements is condensed away. The salary line is now joined in code
  with exactly one space between range, currency and period.
- **Modal dismiss race hardening.** SuccessModal and ProjectFormModal now
  re-check after Bootstrap's show transition settles, so a fast dismiss can no
  longer leave a modal stuck on screen (was causing flaky e2e under parallel
  load).

## [1.4.8.1] - 2026-12-11

### 🐛 Fixes

- **Public (Nuxt) navbar menu parity.** The logged-in user menu on public
  portfolio pages now includes Export Settings, Presentation, Job Applications,
  Additional Projects and Analytics (previously it stopped at PDF Settings),
  plus a direct Job Applications icon link — for every non-guest user, not
  just admins.

## [1.4.8] - 2026-12-11

### ✨ Features

- **Additional Projects (lightweight overflow list).** Owners can now maintain
  a compact list of extra projects (name, one-line summary, tech stack, live
  and repo links) via the new `/api/v1/me/additional-projects` CRUD endpoints
  (Flyway V16). Visible entries render as compact bullets in Brief/Full PDF
  and Markdown exports (gated on the projects section) and are exposed
  read-only in the public portfolio payload. Backup/restore round-trips the
  list additively; legacy backups without the block leave existing rows
  untouched.

### 🐛 Fixes

- **Presentation item matrix is identifiable and complete.** `GET
  /api/v1/me/presentation` now returns the union of ALL owned items
  (experience, project, skill, qualification, testimonial) with persisted
  tri-state flags overlaid (missing rows default to INHERIT, orphan rows are
  excluded), and each item carries a human-readable `label` and
  `description` derived from its owning entity.
- **Job applications can be created in any status.** `POST
  /api/v1/me/job-applications` accepts optional `status` and `appliedAt`;
  when an applied-or-later status is chosen without a date, `appliedAt` is
  defaulted (discovered date, else now). Status changes to applied-or-later
  on update stamp `appliedAt` likewise when it is still unset.

## [1.4.7.4] - 2026-12-03

### 🎨 Startup banner

- Added `by` between the ForkMyFolio and NemesisNet ASCII banners.

## [1.4.7.3] - 2026-12-03

### 🎨 Startup banner

- Replaced the hand-drawn block letters with the owner-supplied **ForkMyFolio**
  and **NemesisNet** ASCII banners. Spring's banner is still printed first.

## [1.4.7.2] - 2026-12-03

### 🧹 Startup polish

- Custom **ForkMyFolio / NemesisNet ASCII banner** now prints alongside the
  Spring banner at startup.
- Removed the deprecated no-op `SkillSeeder` class and its startup warning.
- Excluded transitive `commons-logging` from `google-api-client`, removing the
  Spring-JCL conflict warning.
- Quieted the intentional `AuthenticationProvider` advisory from Spring
  Security.

## [1.4.7] - 2026-12-03

### 🐛 Fixes

- **Brief CV preview no longer 500s.** `ModernTemplate.createRightColumn` sorted
  the qualifications list in place; DTO/cached lists can be immutable, so
  `List.sort()` threw `UnsupportedOperationException`. It now copies before sorting.
- **Announcements no longer 500 when an announcement has a sender.** The list
  endpoint mapped a lazy `User` proxy outside the session; it is now
  `@Transactional(readOnly = true)`, matching the admin message-list pattern.
- **Job tracker dark/light mode readability.** Card, Kanban column and detail
  modal surfaces use theme variables instead of hardcoded white backgrounds.

## [1.4.6] - 2026-11-30

### ⚡ Performance / architecture

- **Owner read caches now hold DTOs in the shared Redis cache**, not JPA
  entities in each instance's memory. A new `OwnerReadCache` component at the
  HTTP boundary caches `List<ProjectDto>`, `List<SkillDto>` and
  `List<UserSettingDto>` per user UUID; all mutations (including backup
  restore and global setting edits) evict the affected caches. This makes the
  app stateless across backends sharing a DB + Redis cluster and removes
  per-request DTO mapping cost. A per-cache Jackson config types DTO elements
  correctly without changing the existing `publicPortfolios` cache config.
  DEV open-loop: 200 req/s at p95 **9.7 ms**, 400 req/s at p95 **8 ms**, 0 errors.

## [1.4.5] - 2026-11-30

### ⚡ Performance

- **Owner-facing reads are cached in-process.** `/me/projects`, `/me/skills`,
  `/me/settings` and the global settings list no longer re-query MySQL on every
  request. A dedicated `localCacheManager` stores the read models in memory
  (the Redis cache cannot serialize JPA entities with lazy relations); all
  create/update/delete paths evict the affected cache, so saves stay visible
  immediately. DEV open-loop: 200 req/s at p95 **14 ms** and 400 req/s at p95
  **15 ms**, 0 errors. Backend 523/523 and full e2e green.

## [1.4.4] - 2026-11-30

### ✨ Features

- **Multi-format presentations, Phase 1.** One profile can now be presented as
  an Online Portfolio, a **Brief CV** and a **Full CV**, each with independent
  section inclusion/order and per-item tri-state visibility
  (`INCLUDE`/`EXCLUDE`/`INHERIT`). New Flyway **V15** migration adds the two
  presentation tables with an explicit `INHERIT` backfill; existing exports and
  public pages are unchanged by default (owner preferences never affect PUBLIC
  exports). New owner-only endpoints: `GET/PUT /api/v1/me/presentation`,
  `.../sections`, `.../items`, and real PDF preview at
  `GET|POST /api/v1/me/presentation/preview/{brief|full}` (POST renders an
  unsaved draft). The admin UI adds a Presentation page with three tabs,
  section ordering, an item-visibility matrix and a real preview dialog
  (website = real SSR iframe; Brief/Full = inline PDF from the real generator).
  Backup/restore round-trips the new config additively; old backups still
  restore. Tags, presets and relevance remain in later phases.

### 🐛 Fixes

- **Rate-limit budgets are now environment-configurable.** The six Bucket4j
  budgets (guest/auth general, guest/auth download and guest/auth analytics)
  were hardcoded; they now read `app.rate-limit.*` properties (env names
  `APP_RATELIMIT_*`, documented in `.env.example`) while keeping exactly the
  previous defaults. Non-positive capacities, refill amounts or refill periods
  fall back to those defaults, so a bad value can never produce a zero/unlimited
  bucket or a startup failure.

- **Project form modal no longer gets stuck open** when Save is clicked during
  its show transition (same Bootstrap race previously fixed for SuccessModal);
  forced cleanup runs when `hide()` no-ops. Flaky critical-path e2e is now
  deterministic.
- The two legacy guest qualification/testimonial endpoints now filter
  `isVisible` like the public portfolio pages, closing a hidden-content leak.

## [1.4.3] - 2026-11-27

### 🐛 Fixes

- **Account edits no longer return HTTP 500.** `PUT /api/v1/me` failed on every
  save because a stale `@CacheEvict(key = "#currentUser.slug")` referenced a
  parameter that no longer exists after the security-context refactor; Spring
  evaluated the key to `null` and threw `EL1007E`. Cache invalidation now uses
  the existing programmatic helper with the loaded user's real slug.

## [1.4.2] - 2026-11-27

### ✨ Features

- **Admin user edit now saves the email address.** The admin edit form has
  always shown an Email field, but the backend silently discarded it. `PUT
  /api/v1/admin/users/{id}` now accepts an optional `email` (validated, trimmed;
  blank/omitted keeps the current address). A duplicate owned by another account
  is rejected with a clear 409 instead of a database unique-constraint error.
  The account id, password hash, roles, slug and portfolio data are untouched.

### 🐛 Fixes

- **Immutable role collections no longer break admin updates.** Programmatic
  callers passing `Set.of(...)` used to throw `UnsupportedOperationException`
  during Hibernate merge; roles are copied into a mutable set before saving.
- **Admin Users row actions restyled** into compact 28×28 icon buttons in a
  single horizontal group. Soft delete now uses a distinct "user-x" icon from
  the permanent-delete trash icon; confirmation wording is unchanged.

## [1.4.1] - 2026-11-27

### ✨ Features

- **"Use a different account" on the login/signup forms.** The SSO button now
  has a companion link that sends `prompt=login` to the IdP (custom
  authorization-request resolver), forcing Keycloak's login form even when a
  browser SSO session exists — so a different email/password can be used.

## [1.4.0] - 2026-11-27

### ✨ Features

- **Admin Users page: Restore and Hard Delete.** Inactive (soft-deleted)
  accounts are now listed and can be restored with one click. Every user has a
  Hard Delete action behind an explicit permanent-delete confirmation modal.
  New ADMIN-only endpoints: `POST /admin/users/{id}/restore` and
  `DELETE /admin/users/{id}/hard`. Guards prevent self-delete and deleting the
  last active ADMIN; child rows are cleaned in FK-safe order and announcements
  authored by a deleted user are retained with a null sender.

### 🐛 Bug Fixes

- **Logout is sticky.** After an explicit logout (SPA or Nuxt navbar), the
  shared `fmf_logged_out` marker prevents `initAuth()` from silently
  re-authenticating from a surviving refresh cookie. Any real login clears it.

## [1.3.4] - 2026-11-27

### 🐛 Bug Fixes

- **OAuth callback no longer 500s on a rejected redirect URI.** If the
  `redirect_uri` cookie is not on the allowlist (stale Portainer env), the
  success handler now **ignores it and redirects to the SPA's own
  `/oauth2/redirect`** with the token. This keeps the login working and avoids
  an open redirect; previously it threw `BadRequestException`, rendered as a
  Whitelabel HTTP 500.

## [1.3.3] - 2026-11-26

### 🐛 Bug Fixes

- **OAuth callback HTTP 500 when linking an existing password account.** Local
  accounts are created with an immutable `Set.of(...)` roles collection;
  Hibernate's merge on save could clear it and throw
  `UnsupportedOperationException`. The provisioner now always hands Hibernate a
  mutable copy before saving an existing user, preserving the roles.
- **OAuth callback HTTP 500 "Unauthorized Redirect URI" on same-host staging.**
  When `APP_OAUTH2_AUTHORIZEDREDIRECTURIS` is stale/missing, the validator now
  also trusts the operator-configured Keycloak callback host
  (`APP_OAUTH2_KEYCLOAK_REDIRECT_URI`) for same-host SPA redirects. Foreign
  origins are still rejected.

## [1.3.2] - 2026-11-26

### 🔄 Authentication

- **One account, either login method.** When an SSO email matches an existing
  LOCAL account, the IdP identity is now **linked onto that same account**
  instead of being rejected. Password hash, roles, slug and id are preserved,
  so the user can log in with their password or with SSO at any time.
  Applies to the `KEYCLOAK` provider; disabled accounts are still rejected.

### ✅ Testing

- Backend battery **465/465**, including a real-MySQL test proving the linked
  account retains its ADMIN role and password hash and still authenticates with
  the original password. Frontend/e2e unchanged from v1.3.1.

## [1.3.1] - 2026-11-26

### 🐛 Bug Fixes / UI

- **SSO button is vendor-neutral and only on auth forms.** The label is now
  **"Sign in with SSO"** (no provider brand disclosed), rendered as an
  alternative on both `/login` and `/register` when enabled. Removed the
  sign-in link from the Nuxt public-site navbar entirely and dropped the
  unused `NUXT_PUBLIC_SOCIAL_LOGIN_ENABLED` flag/config.
- No backend or proxy changes in this patch; v1.3.0 OIDC plumbing is unchanged.

### ✅ Testing

- Backend **465/465** (unchanged), admin vitest **200/200**, public **72/72**,
  Playwright **107/107**, ESLint clean, frontend builds succeeded.

## [1.3.0] - 2026-11-26

### ✨ Features

- **Keycloak / OIDC social login (opt-in).** The stack now ships provisions for
  OIDC login end-to-end: backend OIDC registration + user provisioning, Vue
  "Sign in with Keycloak" button and `/oauth2/redirect` callback, optional Nuxt
  entry link, and `/oauth2/` routes in both nginx templates. Enabled entirely
  via environment variables (`KEYCLOAK_CLIENT_ID`, `KEYCLOAK_CLIENT_SECRET`,
  `KEYCLOAK_ISSUER_URI`, `VITE_SOCIAL_LOGIN_ENABLED`, `VITE_SOCIAL_PROVIDERS`,
  `NUXT_PUBLIC_SOCIAL_LOGIN_ENABLED`) — **no IdP URL or secret in the repo**.
  New Flyway migration `V14` adds `KEYCLOAK` to the provider enum; accounts are
  linked by `(provider, provider_id)` then email, never merged silently with a
  LOCAL account, and always receive `ROLE_USER`.

### 🔒 Security / hardening

- OAuth2 success and failure handlers share one redirect allowlist and one
  refresh-cookie factory with password login. Backend starts with no Keycloak
  configured (harmless local placeholder issuer; no eager HTTP discovery).

### ✅ Testing

- Backend battery **465/465**, admin vitest **198/198**, public **74/74**,
  Playwright **107/107** (4 new e2e pins across both projects for the
  `/oauth2/` proxy route and the SPA callback error surface), ESLint clean,
  secret scan CLEAN.

## [1.2.11] - 2026-11-26

### 🐛 Bug Fixes

- **Guest menu leak.** Guest sessions (a guest JWT carries the owner's id with
  `ROLE_GUEST`) could open **Display Settings** and see **My Public Page** in
  both the admin SPA and the public Nuxt navbar; reads worked but saves failed
  with HTTP 403. Both items and the surplus divider are now gated with
  `!isGuest`, and the navbar shows a **Guest** badge instead of the owner's
  name. Guests keep exactly one divider and Logout.
- **Parallel registrations no longer 500.** Two fresh registrations could
  deadlock in `createRefreshToken`: `deleteByUser` on a token-less user locks
  the `user_id` index supremum until commit, colliding with the parallel
  INSERT (MySQL error 1213). A non-locking `existsByUser` probe now skips the
  DELETE when there is nothing to invalidate, and any residual transient lock
  failure is retried (3 attempts, each in a fresh transaction).

### 🔒 Security

- The OAuth2 authorization-request cookie is now **HMAC-signed JSON** keyed
  with the JWT secret. The old Java-native deserialization of an unsigned
  cookie was a gadget-chain RCE surface if the backend was exposed directly.
- **Deactivating an account ends every session**: refresh tokens are revoked
  (dedicated endpoint and admin PUT), existing JWTs and guest JWTs are
  rejected with 401, refresh requests fail, and guest passes whose owner is
  inactive are denied. `DisabledException` is mapped to 401 with a generic
  message (no account enumeration).
- **Login, registration and guest-login are rate-limited** per client IP
  (default 120/5 min, env-tunable). `X-Forwarded-For` is only trusted on the
  nginx-appended hop, `CF-Connecting-IP` is ignored, and forwarded-header
  rewriting is off by default. `/refresh-token` is exempt (every SPA page load
  probes it). Behind Docker NAT the bucket is per-host by design.

### 📝 Documentation

- Corrected material drift before release: admin password is **set-once** (not
  force-synced), public frontend is **Nuxt 4**, social login is **backend-only**
  (no UI/proxy route), admin reset does not force a password change, Swagger is
  not publicly proxied, two frontends plus a proxy (not three), Flyway
  `V1`–`V13` + `V4_1`, cover-letter public visibility applies to the merged PDF
  only, guest read scope, and released-version wording. `README.md`,
  `.env.example`, `docs/FEATURES.md`, `docs/DIAGRAMS.md`, `backend/README.md`,
  `SECURITY.md`, `CONTRIBUTING.md` and `docs/LICENSING_ASSESSMENT.md` updated.

### ✅ Testing

- Gates re-run on DEV before tagging: backend battery **450/450**, admin vitest
  **179/179**, public vitest **72/72**, Playwright **103/103**, ESLint clean on
  touched files, inner-diff secret scan CLEAN. Two load-sensitive e2e budgets
  were raised with comments + TESTING_POLICY §4.1 records (never dropped).

## [1.2.10] - 2026-11-24

### 🐛 Bug Fixes

- **Portfolio visibility is no longer silently changed by profile saves.**
  Saving the public profile or cover letter used to silently **unpublish** the
  portfolio: the profile-update payload declared `visible`/`publiclyVisible` as
  primitive booleans, so any partial save that omitted those keys (which every
  profile/cover-letter save did) wrote `is_public = 0 AND visible = 0` while
  still returning HTTP 200. The visibility fields have been **removed from the
  profile-save endpoint entirely** — a profile save can no longer touch
  visibility under any circumstances. Visibility now has exactly two writers:
  `PUT /api/v1/me/profile/visibility` and `PUT /api/v1/me/profile/indexing`.
  Requests that still send the old keys are safely ignored.
- **Contact-message updates no longer fail with HTTP 500.** Every
  `PUT /api/v1/me/contact-messages/{uuid}` (mark-as-read, mark-as-replied,
  priority, archive) returned 500 with a `LazyInitializationException`: the
  handler had no `@Transactional`, so with `spring.jpa.open-in-view=false` the
  session closed before the response DTO was mapped and the lazy-loaded message
  owner could not be read. The transaction boundary now covers response
  mapping, matching the read endpoints.
- **Admin contact-message list no longer fails with HTTP 500.**
  `GET /api/v1/admin/contact-messages` had the identical lazy-mapping defect
  and is fixed the same way.
- **Display Settings no longer shows a false "data mismatch" error.** Saving
  with no effective change (e.g. toggling a section off then back on) now
  reports success instead of "Could not save settings due to a data mismatch".
  Genuine mismatches (a changed setting missing from the server) still error.
- **Visibility copy clarified** on Display Settings: the master "Portfolio is
  Public" and search-indexing switches are documented as saving automatically.

### ✅ Testing

- 10 new full-context integration regression tests through real HTTP against
  real MySQL, deliberately run **without** an ambient test transaction so they
  reproduce (and therefore pin) the exact production conditions of both bugs:
  `ProfileVisibilityPartialUpdateIntegrationTest` (4) and
  `ContactMessageUpdateIntegrationTest` (6).
- Frontend regression specs for the visibility switch contract and the
  no-op save path (admin suite now 132 tests; public suite 69).
- Backend suite: **409/409** green.

## [1.2.9] - 2026-11-23

### ✨ Features

- **Skills catalogue review + business/operations skills**: expanded seeded
  skills catalogue, owner-focused business/operations skill entries, and the
  matching loader/test coverage.

### 🐛 Bug Fixes

- **Experience ordering**: manual experience positions now persist reliably
  (an immutable-set merge failure previously rolled back entire saves of
  skill-less entries), position `0` gains automatic chronological placement,
  and ordering is now consistent across admin, public pages, API and all PDF/
  Markdown exports.

### 📚 Documentation

- Full-system feature list (`docs/FEATURES.md`) and architecture diagrams
  (`docs/DIAGRAMS.md`).

Earlier releases (v1.0.0 – v1.2.8) are documented by their git tags.

## [Unreleased] - 2026-01-14

### 🎨 UI & UX Improvements

- **Navbar Layout Correction**: Resolved a large gap in the navbar by removing an incorrect `min-width` restriction on the `AnnouncementDropdown` component.
- **Theme-Adaptive Styling**: Standardized all public pages (Home, Skills, Experience, etc.) to use semantic glassmorphism classes (`glass-title`, `glass-description`), ensuring perfect contrast and visibility in both light and dark modes.
- **Registration Flow Stability**: Refactored the Terms & Conditions modal to ensure reliable policy loading and prevent navigation loops during onboarding.

### 🐛 Bug Fixes

- **Private Profile Graceful Handling**: Fixed a `TypeError` when guests view private portfolios by implementing optional chaining throughout the `HomePage.vue`.
- **Database Schema Compliance**: Resolved a 500 error in visitor stats by expanding the `type` column length to accommodate longer event names.
- **Owner Access to Private Portfolios**: Updated backend and frontend logic to allow authenticated owners to view their own private content while maintaining privacy for visitors.

## [Unreleased] - 2025-12-18

### 🧪 Testing & Quality

- **Test Suite Stabilization**: Successfully stabilized the entire backend test suite, resulting in 94/94 passing tests.
- **Enhanced Service Testing**: Fixed multiple `NullPointerException`s in `RestoreServiceImplTest` by ensuring nested collections in DTOs are correctly initialized and all required mappers are mocked.
- **Controller Serialization Reliability**: Resolved Jackson serialization errors for `LocalDate` and `Unpaged` objects in `AdminControllerTest` and `ExperienceManagementControllerTest` by explicitly configuring `JavaTimeModule` and using `PageRequest`.
- **Standardized API Response Testing**: Updated test assertions to correctly handle the `ApiResponseWrapper` structure, ensuring thorough validation of the unified JSON response format.
- **Graceful Exception Assertion**: Improved `BackupControllerTest` to verify that invalid file type uploads are handled by the `GlobalExceptionHandler`, returning a consistent `400 Bad Request` instead of allowing `ServletException` to propagate.

### 🚀 Infrastructure & Reliability

- **Cross-Platform Flyway Support**: Disabled Flyway checksum validation to allow seamless deployment between Windows development environments and Linux Docker containers, bypassing line-ending mismatches.
- **Idempotent Database Migrations**: Implemented a robust, idempotent migration strategy for MySQL 8.0 using stored procedures. New columns are now added safely only if they do not already exist.
- **Automatic Schema Repair**: Added a `FlywayMigrationStrategy` bean to automatically run `flyway.repair()` on application startup, clearing failed migration states and ensuring system stability.
- **Production Configuration Optimization**: Updated `application.properties` to set `hibernate.ddl-auto=none`, delegating all schema management to Flyway for better production reliability.

### 🐛 Bug Fixes

- **Explicit Password Endpoint Mapping**: Resolved a `NoResourceFoundException` on the password change endpoint by making Controller mappings more explicit.
- **Global Exception Handling**: Enhanced the global exception handler to gracefully handle `NoResourceFoundException`, returning `404 Not Found` instead of a `500 Internal Server Error`.

### ✨ Features

- **Full CRUD for Qualifications**: Implemented a complete set of endpoints for users to manage their academic and professional qualifications.

  - Enhanced the `Qualification` entity with detailed fields like `fieldOfStudy`, `level`, `credentialUrl`, and `institutionLogoUrl`.
  - Created a full vertical slice including a controller, service, repository, mapper, and DTOs, all adhering to the project's clean architecture rules.

- **OAuth2 Authentication**: Implemented a complete, stateless OAuth2 login flow.

  - Users can now register and authenticate using external providers (e.g., Google).
  - Added `HttpCookieOAuth2AuthorizationRequestRepository` to manage the authorization flow without using HTTP sessions, preserving the stateless nature of the API.
  - Created `CustomOAuth2UserService` to process user information from providers, linking them to or creating new `User` accounts.
  - Implemented `OAuth2AuthenticationSuccessHandler` to generate JWT and refresh tokens upon successful login, seamlessly integrating with the existing security model.
  - Implemented `OAuth2AuthenticationFailureHandler` for graceful error handling and redirection.

- **Custom Date Range Validation**: Added a reusable custom validator for date ranges.

  - Created the `@ValidDateRange` annotation to ensure an end date is not before a start date.
  - Implemented `DateRangeValidator` to provide the validation logic.
  - Applied this validation to the `CreateExperienceRequest` and `UpdateExperienceRequest` DTOs to enforce data integrity at the API boundary.

- **Enhanced Data Model Relationships**: Improved data model integrity by establishing clear relationships between entities.
  - Linked `Project` and `Experience` entities to `Skill` via a many-to-many relationship, replacing previous plain-text fields.
  - Updated `Project` and `Experience` DTOs to accept a set of `skillUuids`, allowing for robust relationship management through the API.

### ♻️ Refactoring

- **Architectural Alignment for User Management**: Refactored the admin user management endpoints to strictly adhere to the project's clean architecture principles.

  - All business logic for creating and updating users is now fully encapsulated within the `UserServiceImpl`.
  - The `AdminController` is now a thin layer that delegates directly to the service, passing primitive data from DTOs rather than domain entities.
  - Removed mapping logic from the controller and simplified the `UserMapper`, ensuring a clear separation of concerns.

- **Service Layer Cohesion**: Updated the `UserService` interface to be perfectly in sync with its implementation (`UserServiceImpl`), reinforcing the "program to an interface" principle.

### 🚀 Infrastructure & Configuration

- **Security Configuration**: Updated `SecurityConfig` to integrate and configure the entire OAuth2 login flow, including all custom handlers and services.
- **CORS Configuration**: Improved and centralized CORS configuration within `SecurityConfig` to use the standard `CorsConfigurationSource` bean, enhancing security and maintainability.

### 🗃️ Database

- **Flyway Migration (V8)**: Added a migration to enhance the `qualifications` table with new columns for richer academic data and support for ongoing studies.

- **Flyway Migration (V7)**: Added a new database migration to support OAuth2.
  - Added `provider` (e.g., 'LOCAL', 'GOOGLE') and `provider_id` columns to the `users` table.
  - Modified the `password` column to be nullable to accommodate users who sign up via an external provider and do not have a locally stored password.
- **Flyway Migrations (V4, V5)**: Added migrations for `project_skills` and `experience_skills` join tables to support the new many-to-many relationships.

---
