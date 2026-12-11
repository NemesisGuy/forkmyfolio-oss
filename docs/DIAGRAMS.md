# ForkMyFolio — System Diagrams

**Task:** D2 — Mermaid diagrams for the whole system: end-to-end feature map,
key user flows, auth flow, export flow and the entity-relationship diagram.

Companion to [`FEATURES.md`](FEATURES.md). Sources of truth: the JPA entities
in `backend/src/main/java/com/forkmyfolio/model/` and the Flyway migrations
`V1`–`V16` (+`V4_1`) in `backend/src/main/resources/db/migration/`.
(Refreshed 2026-12-11 for v1.4.8.3: presentation formats, additional
projects, owner-read Redis caches, SSO linking/prompt=login.)

---

## 1. End-to-end feature map

```mermaid
flowchart TB
    subgraph Actors["Actors"]
        V["Anonymous visitor"]
        O["Portfolio owner (USER)"]
        A["Administrator (ADMIN)"]
        G["Guest (guest pass)"]
    end

    subgraph Frontends["Frontends"]
        N["Nuxt 4 SSR public site<br/>frontend-public"]
        S["Vue 3 admin SPA<br/>frontend-admin"]
    end

    subgraph API["Spring Boot REST API - /api/v1"]
        AUTH["Auth<br/>/auth, /oauth2"]
        MGMT["Owner management<br/>/me, /management"]
        PRES["Presentations &amp; additional projects<br/>/me/presentation, /me/additional-projects"]
        PUB["Public reads<br/>/portfolios, /settings, /skills, /policies"]
        ADM["Administration<br/>/admin"]
        ANA["Analytics<br/>/me/analytics, /public/analytics"]
    end

    subgraph Data["Data &amp; storage"]
        DB[("MySQL 8<br/>Flyway V1 to V16 + V4_1")]
        RD[("Redis 7<br/>publicPortfolios + owner-read DTO caches")]
        BKP["Versioned JSON backups<br/>user and system"]
    end

    subgraph External["External services"]
        P1["OAuth2 providers<br/>Google, GitHub<br/>(backend-only in UI)"]
        P3["Keycloak / OIDC<br/>(optional, env-enabled)"]
        P2["Umami / GA4<br/>tracking"]
    end

    V --> N
    G --> S
    O --> S
    A --> S
    N --> PUB
    S --> AUTH
    S --> MGMT
    S --> PRES
    S --> ANA
    S --> ADM
    AUTH --> P1
    AUTH --> P3
    MGMT --> DB
    PRES --> DB
    PUB --> DB
    ADM --> DB
    ANA --> DB
    PUB --> RD
    MGMT -. "evict on write" .-> RD
    MGMT --> BKP
    ADM --> BKP
    N -. "tracking script" .-> P2
```

---

## 2. Key user flows

### 2.1 Visitor browses and contacts an owner

```mermaid
sequenceDiagram
    actor V as Visitor
    participant W as Nuxt public site
    participant API as Backend API
    participant R as Redis
    participant DB as MySQL

    V->>W: Open /:slug
    W->>API: GET /api/v1/portfolios/:slug
    alt cache hit
        API-->>W: Cached portfolio JSON
    else cache miss
        API->>DB: Load owner and content
        API-->>W: Portfolio JSON
    end
    W-->>V: Rendered portfolio page
    Note over W: Page and section views increment visitor stats
    V->>W: Submit contact form
    W->>API: POST /api/v1/portfolios/:slug/contact-messages
    API->>DB: Insert contact message
    API-->>W: Accepted
    V->>W: Download PDF, Markdown or vCard
    W->>API: GET /api/v1/portfolios/:slug/pdf
    API->>DB: Load content filtered by visibility
    API-->>V: Generated file, counted as a download stat
```

### 2.2 Owner builds and publishes a portfolio

```mermaid
sequenceDiagram
    actor O as Owner
    participant S as Vue admin SPA
    participant API as Backend API
    participant DB as MySQL
    participant R as Redis

    O->>S: Register or login
    S->>API: POST /api/v1/auth/register or /login
    API-->>S: Access token plus refresh cookie
    loop Content authoring
        O->>S: Edit profile, projects, additional projects, skills, experience
        S->>API: POST, PUT or DELETE /api/v1/me/...
        API->>DB: Persist change
        API->>R: Evict publicPortfolios + owner-read caches
    end
    O->>S: Toggle is_public and section settings (incl. cover-letter switch)
    S->>API: PUT /api/v1/me/profile and /me/settings
    API->>DB: Persist visibility flags
    O->>S: Configure Brief/Full presentation, preview, track job applications
    S->>API: PUT /me/presentation, POST /me/presentation/preview, /me/job-applications
    API-->>S: Saved config / rendered preview / application list
    O->>S: Open analytics dashboard
    S->>API: GET /api/v1/me/analytics/summary
    API-->>S: Portfolio metrics
```

### 2.3 Guest pass access (read-only)

```mermaid
sequenceDiagram
    actor O as Owner
    actor G as Guest
    participant S as Vue admin SPA
    participant API as Backend API

    O->>S: Create guest pass
    S->>API: POST /api/v1/management/guest-passes
    API-->>S: Secret token, shown once
    O->>G: Share token out of band
    G->>S: Open /guest-access and enter token
    S->>API: POST /api/v1/auth/guest-login
    API->>API: Validate token and expiry
    API-->>S: Guest JWT, ROLE_GUEST, read-only
    G->>S: Browse owner dashboard content
    S->>API: GET /api/v1/me/...
    API-->>S: Read-only data
    Note over S,API: Any mutation with a guest JWT returns 403
```

---

## 3. Authentication flow

```mermaid
sequenceDiagram
    actor U as User
    participant F as Frontend SPA
    participant API as Auth API
    participant DB as MySQL
    participant P as OAuth2 provider

    rect rgb(240, 248, 255)
    Note over U,P: Local registration and login
    U->>F: Submit registration form with terms accepted
    F->>API: POST /api/v1/auth/register
    API->>DB: Create user and USER role
    API-->>F: Access token plus refresh cookie
    U->>F: Login with email and password
    F->>API: POST /api/v1/auth/login
    API->>DB: Verify credentials
    API-->>F: Access token plus refresh cookie
    end

    rect rgb(240, 255, 240)
    Note over U,P: Session maintenance
    F->>API: POST /api/v1/auth/refresh-token
    API->>API: Rotate refresh token, revoke old
    API-->>F: New access token
    F->>API: POST /api/v1/auth/logout
    API-->>F: Refresh cookie cleared
    F->>F: Set sticky-logout marker (no silent SSO re-authentication)
    end

    rect rgb(255, 248, 240)
    Note over U,P: Social login (Keycloak/OIDC; opt-in via env flags)
    U->>F: Choose "Sign in with SSO" on the login/register form (rendered only when enabled)
    F->>API: Full-page GET /oauth2/authorize/keycloak + redirect_uri (SPA origin)
    API-->>P: Redirect to IdP authorization endpoint
    P-->>API: GET /oauth2/callback/keycloak (through proxy)
    API->>DB: Link or create user (provider id + OIDC claims)
    API->>DB: Same email on a LOCAL account? Link it - password, roles, slug and data preserved
    U->>F: "Use a different account" re-runs authorize with prompt=login
    API-->>F: Redirect to /oauth2/redirect?token=<app JWT> + refresh cookie
    F->>API: GET /me with token (mirror of password login)
    F->>F: Publish auth state, navigate to dashboard
    Note over U,P: SPA runtime config exposes only a boolean + provider id; no issuer URL or secret. Google/GitHub stay backend-only UI-wise.
    end

    rect rgb(255, 240, 245)
    Note over U,P: Guest and backup credentials
    U->>API: POST /api/v1/auth/guest-login with pass token
    API-->>F: Guest JWT scoped to the owner
    U->>API: POST /api/v1/auth/verify-password
    API-->>F: Short-lived backup token for export or restore
    end
```

---

## 4. Export and download flow

```mermaid
flowchart TD
    START["Download request<br/>PDF, Markdown, vCard or cover letter"] --> WHO{"Requester is<br/>the portfolio owner?"}
    WHO -->|"Yes"| MODE["Visibility OWNER<br/>includes hidden sections"]
    WHO -->|"No"| PUBV["Visibility PUBLIC<br/>public filters applied<br/>owner presentation config IGNORED"]
    MODE --> PRESCTX["Resolve PresentationContext<br/>WEBSITE/BRIEF/FULL sections + order<br/>per-item tri-state INCLUDE/EXCLUDE/INHERIT"]
    PRESCTX --> SET
    PUBV --> SET
    SET["Resolve effective settings<br/>export.mode, export.section.*, template<br/>+ visible Additional Projects when projects section included"]
    SET --> TPL{"Format"}
    TPL -->|"PDF"| RENDER["Render with selected template<br/>modern, elegance, classic, metro-light,<br/>executive, modern-minimal, technical, business-card"]
    TPL -->|"Markdown"| MD["Render Markdown document"]
    TPL -->|"vCard"| VC["Render vCard"]
    TPL -->|"Cover letter"| CL{"export.coverletter.mode"}
    CL -->|"OFF"| SKIP["404 - no cover letter"]
    CL -->|"IN_PDF"| MERGE["Merged into portfolio PDF"]
    CL -->|"SEPARATE"| CLPDF["Render separate cover letter PDF"]
    RENDER --> TRACK
    MD --> TRACK
    VC --> TRACK
    MERGE --> TRACK
    CLPDF -. "owner-only, not tracked" .-> OUT
    SKIP --> NOTHING["No file returned"]
    TRACK["Record visitor stat<br/>PDF_DOWNLOAD, MARKDOWN_DOWNLOAD, VCARD_DOWNLOAD"]
    TRACK --> OUT["Stream file to the client"]
```

---

## 5. Entity-relationship diagram

27 diagram blocks: 24 JPA `@Entity` classes plus join tables / value
collections (the three newest entities are `AdditionalProject`,
`PresentationSectionConfig` and `PresentationItemVisibility` — Flyway
V15/V16). Internal `BIGINT` primary keys are paired with external
`UUID` identifiers on user-facing entities (the "internal Long ID / external
UUID ID" standard). Join tables are shown as entities.

```mermaid
erDiagram
    USERS ||--o{ USER_ROLES : has
    USERS ||--o| PORTFOLIO_PROFILES : owns
    USERS ||--o{ REFRESH_TOKENS : has
    USERS ||--o{ PROJECTS : owns
    USERS ||--o{ EXPERIENCES : owns
    USERS ||--o{ QUALIFICATIONS : earns
    USERS ||--o{ TESTIMONIALS : receives
    USERS ||--o{ USER_SKILLS : picks
    USERS ||--o{ USER_SETTINGS : configures
    USERS ||--o{ CONTACT_MESSAGES : receives
    USERS ||--o{ GUEST_PASSES : issues
    USERS ||--o{ JOB_APPLICATIONS : tracks
    USERS ||--o{ ANNOUNCEMENTS : sends
    USERS ||--o{ ANNOUNCEMENT_READS : marks
    USERS ||--o{ USER_ANALYTICS_CONFIG : configures
    USERS ||--o{ ADDITIONAL_PROJECTS : lists
    USERS ||--o{ PRESENTATION_SECTION_CONFIG : configures
    USERS ||--o{ PRESENTATION_ITEM_VISIBILITY : sets
    PROJECTS ||--o{ KEY_FEATURES : lists
    PROJECTS ||--o{ PROJECT_SKILLS : contains
    SKILLS ||--o{ PROJECT_SKILLS : tags
    EXPERIENCES ||--o{ EXPERIENCE_SKILLS : contains
    SKILLS ||--o{ EXPERIENCE_SKILLS : tags
    USER_SKILLS }o--|| SKILLS : references
    JOB_APPLICATIONS ||--o{ JOB_APPLICATION_NOTES : notes
    ANNOUNCEMENTS ||--o{ ANNOUNCEMENT_READS : read_by

    USERS {
        BIGINT id PK
        BINARY uuid UK
        VARCHAR slug UK
        VARCHAR email UK
        VARCHAR first_name
        VARCHAR last_name
        VARCHAR password
        VARCHAR profile_image_url
        ENUM provider
        VARCHAR provider_id
        BIT active
        BIT email_verified
        DATETIME password_last_changed_at
        DATETIME terms_accepted_at
        VARCHAR terms_version
        DATETIME created_at
        DATETIME updated_at
    }

    USER_ROLES {
        BIGINT user_id PK, FK
        ENUM role PK
    }

    REFRESH_TOKENS {
        BIGINT id PK
        VARCHAR token UK
        DATETIME expiry_date
        BIGINT user_id FK
    }

    PORTFOLIO_PROFILES {
        BIGINT id PK
        BINARY uuid UK
        BIGINT user_id FK, UK
        VARCHAR headline
        TEXT summary
        VARCHAR public_email
        VARCHAR website_url
        VARCHAR linkedin_url
        VARCHAR github_url
        VARCHAR resume_url
        VARCHAR resume_image_url
        VARCHAR location
        TEXT cover_letter_template
        BIT visible
        BIT is_public
        BOOLEAN search_indexable
        DATETIME created_at
        DATETIME updated_at
    }

    PROJECTS {
        BIGINT id PK
        VARCHAR uuid UK
        BIGINT user_id FK
        VARCHAR title
        TEXT description
        INT display_order
        VARCHAR image_url
        VARCHAR media_url
        VARCHAR live_url
        VARCHAR repo_url
        BIT visible
        DATETIME created_at
        DATETIME updated_at
    }

    KEY_FEATURES {
        BIGINT id PK
        VARCHAR uuid UK
        BIGINT project_id FK
        VARCHAR value
        INT display_order
    }

    PROJECT_SKILLS {
        BIGINT project_id PK, FK
        BIGINT skill_id PK, FK
    }

    SKILLS {
        BIGINT id PK
        BINARY uuid UK
        VARCHAR name UK
        ENUM level
        VARCHAR category
        VARCHAR icon
        LONGTEXT description
        BIT visible
        DATETIME created_at
        DATETIME updated_at
    }

    USER_SKILLS {
        BIGINT id PK
        BINARY uuid UK
        BIGINT user_id FK
        BIGINT skill_id FK
        ENUM level
        LONGTEXT description
        BIT visible
        DATETIME created_at
        DATETIME updated_at
    }

    EXPERIENCES {
        BIGINT id PK
        VARCHAR uuid UK
        BIGINT user_id FK
        VARCHAR job_title
        VARCHAR company_name
        VARCHAR company_url
        VARCHAR company_logo_url
        VARCHAR location
        ENUM location_type
        ENUM employment_type
        DATE start_date
        DATE end_date
        TEXT description
        TEXT achievements
        INT display_order
        BIT visible
        DATETIME created_at
        DATETIME updated_at
    }

    EXPERIENCE_SKILLS {
        BIGINT experience_id PK, FK
        BIGINT skill_id PK, FK
    }

    QUALIFICATIONS {
        BIGINT id PK
        VARCHAR uuid UK
        BIGINT user_id FK
        VARCHAR qualification_name
        VARCHAR institution_name
        VARCHAR institution_logo_url
        VARCHAR institution_website
        VARCHAR field_of_study
        ENUM level
        INT start_year
        INT completion_year
        VARCHAR grade
        VARCHAR credential_url
        BIT still_studying
        BIT visible
        DATETIME created_at
        DATETIME updated_at
    }

    TESTIMONIALS {
        BIGINT id PK
        VARCHAR uuid UK
        BIGINT user_id FK
        TEXT quote
        VARCHAR author_name
        VARCHAR author_title
        BIT visible
        DATETIME created_at
        DATETIME updated_at
    }

    CONTACT_MESSAGES {
        BIGINT id PK
        VARCHAR uuid UK
        BIGINT user_id FK
        VARCHAR name
        VARCHAR email
        TEXT message
        ENUM priority
        BIT is_read
        BIT is_replied
        BIT is_archived
        DATETIME created_at
    }

    SETTINGS {
        BIGINT id PK
        VARCHAR uuid UK
        VARCHAR name UK
        VARCHAR value
        VARCHAR description
    }

    USER_SETTINGS {
        BIGINT id PK
        BINARY uuid UK
        BIGINT user_id FK
        VARCHAR name
        VARCHAR value
    }

    VISITOR_STATS {
        BIGINT id PK
        VARCHAR type UK
        VARCHAR ref_id UK
        BIGINT count
        DATETIME updated_at
    }

    ANNOUNCEMENTS {
        BIGINT id PK
        BINARY uuid UK
        VARCHAR title
        TEXT message
        ENUM target_role
        BIGINT sender_id FK
        DATETIME created_at
    }

    ANNOUNCEMENT_READS {
        BIGINT id PK
        BIGINT user_id FK
        BIGINT announcement_id FK
        DATETIME read_at
    }

    GUEST_PASSES {
        BIGINT id PK
        BINARY uuid UK
        VARCHAR token UK
        VARCHAR label
        TIMESTAMP expires_at
        BIGINT user_id FK
        TIMESTAMP created_at
        TIMESTAMP updated_at
    }

    JOB_APPLICATIONS {
        BIGINT id PK
        VARCHAR uuid UK
        BIGINT user_id FK
        VARCHAR job_title
        VARCHAR company_name
        VARCHAR job_location
        VARCHAR job_type
        VARCHAR application_url
        VARCHAR resume_version
        TEXT job_description
        VARCHAR work_arrangement
        DATE discovered_at
        DATE deadline_at
        DATE follow_up_at
        DATETIME interview_at
        DATE assessment_at
        VARCHAR recruiter_name
        VARCHAR recruiter_email
        VARCHAR contact_details
        VARCHAR salary_range
        VARCHAR salary_currency
        VARCHAR salary_period
        ENUM status
        DATETIME status_updated_at
        DATETIME applied_at
        BIT visible
        DATETIME created_at
        DATETIME updated_at
    }

    JOB_APPLICATION_NOTES {
        BIGINT id PK
        VARCHAR uuid UK
        BIGINT job_application_id FK
        TEXT content
        DATETIME created_at
    }

    ANALYTICS_CONFIG {
        BIGINT id PK
        CHAR uuid UK
        ENUM provider
        BOOLEAN tracking_enabled
        BOOLEAN reporting_enabled
        VARCHAR umami_base_url
        VARCHAR umami_website_name
        VARCHAR umami_website_id
        VARCHAR umami_script_path
        VARCHAR umami_recorder_path
        VARCHAR ga4_measurement_id
        BOOLEAN recorder_enabled
        TEXT umami_api_key_cipher
        VARCHAR umami_api_key_last4
        DATETIME created_at
        DATETIME updated_at
    }

    USER_ANALYTICS_CONFIG {
        BIGINT id PK
        CHAR uuid UK
        BIGINT user_id FK, UK
        ENUM mode
        ENUM provider
        BOOLEAN tracking_enabled
        BOOLEAN reporting_enabled
        VARCHAR umami_base_url
        VARCHAR umami_website_name
        VARCHAR umami_website_id
        VARCHAR umami_script_path
        VARCHAR umami_recorder_path
        VARCHAR ga4_measurement_id
        BOOLEAN recorder_enabled
        TEXT umami_api_key_cipher
        VARCHAR umami_api_key_last4
        DATETIME created_at
        DATETIME updated_at
    }

    ADDITIONAL_PROJECTS {
        BIGINT id PK
        CHAR uuid UK
        BIGINT user_id FK
        VARCHAR name
        VARCHAR summary
        VARCHAR tech_stack
        VARCHAR live_url
        VARCHAR repo_url
        INT display_order
        BOOLEAN visible
        DATETIME created_at
        DATETIME updated_at
    }

    PRESENTATION_SECTION_CONFIG {
        BIGINT user_id PK, FK
        VARCHAR format PK
        VARCHAR section_key PK
        VARCHAR inclusion
        INT sort_order
    }

    PRESENTATION_ITEM_VISIBILITY {
        BIGINT user_id PK, FK
        VARCHAR item_type PK
        CHAR item_uuid PK
        VARCHAR website_visibility
        VARCHAR brief_visibility
        VARCHAR full_visibility
    }
```

Notes:

- `VISITOR_STATS` has a composite unique key on `(type, ref_id)` rather than a
  foreign key — counters are keyed by slug or section reference string.
- `SETTINGS` is global (platform defaults); `USER_SETTINGS` holds per-user
  overrides merged into effective settings at read time.
- `ANALYTICS_CONFIG` is the platform-wide provider configuration (never
  exposed through the public settings API); `USER_ANALYTICS_CONFIG` is the
  per-user `INHERIT / OWN / DISABLED` override.
- `user_roles` stores `ADMIN` / `USER` only - the `GUEST` role exists solely
  inside guest JWTs and is not persisted.
- `PRESENTATION_SECTION_CONFIG` keys per-user section visibility/order per
  format (`WEBSITE`/`BRIEF`/`FULL`); `PRESENTATION_ITEM_VISIBILITY` keys
  tri-state per-item visibility per format by `(item_type, item_uuid)` —
  missing rows mean `INHERIT` (V15).
- `ADDITIONAL_PROJECTS` is the lightweight overflow list (V16); `USERS.provider`
  includes `KEYCLOAK` since V14.
