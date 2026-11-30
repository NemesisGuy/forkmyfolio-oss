-- Phase 1 (multi-format profiles): per-format section configuration and
-- per-item tri-state visibility. NEW migration only — V1..V14 are immutable.
-- Every backfilled value is INHERIT/INCLUDE so existing users' exports and
-- website views are byte-for-byte unchanged until they explicitly opt in.

CREATE TABLE presentation_section_config (
    user_id     BIGINT NOT NULL,
    format      VARCHAR(16) NOT NULL,
    section_key VARCHAR(32) NOT NULL,
    inclusion   VARCHAR(16) NOT NULL DEFAULT 'INCLUDE',
    sort_order  INT NOT NULL,
    PRIMARY KEY (user_id, format, section_key),
    CONSTRAINT fk_psc_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT chk_psc_inclusion CHECK (inclusion IN ('INCLUDE','EXCLUDE')),
    CONSTRAINT chk_psc_format CHECK (format IN ('WEBSITE','BRIEF','FULL'))
);

CREATE TABLE presentation_item_visibility (
    user_id            BIGINT NOT NULL,
    item_type          VARCHAR(24) NOT NULL,
    item_uuid          CHAR(36) NOT NULL,
    website_visibility VARCHAR(16) NOT NULL DEFAULT 'INHERIT',
    brief_visibility   VARCHAR(16) NOT NULL DEFAULT 'INHERIT',
    full_visibility    VARCHAR(16) NOT NULL DEFAULT 'INHERIT',
    PRIMARY KEY (user_id, item_type, item_uuid),
    CONSTRAINT fk_piv_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT chk_piv CHECK (website_visibility IN ('INCLUDE','EXCLUDE','INHERIT')
          AND brief_visibility IN ('INCLUDE','EXCLUDE','INHERIT')
          AND full_visibility IN ('INCLUDE','EXCLUDE','INHERIT'))
);

CREATE INDEX idx_piv_user_type ON presentation_item_visibility(user_id, item_type);

-- Explicit section backfill (7 canonical sections x 3 formats, INCLUDE in
-- canonical order). Derived tables use UNION ALL because MySQL does not allow
-- column aliases on a VALUES row constructor.
INSERT INTO presentation_section_config (user_id, format, section_key, inclusion, sort_order)
SELECT u.id, f.format, s.section_key, 'INCLUDE', s.sort_order
FROM users u
CROSS JOIN (
    SELECT 'WEBSITE' AS format, 1 AS sort_order
    UNION ALL SELECT 'BRIEF', 2
    UNION ALL SELECT 'FULL', 3
) f
CROSS JOIN (
    SELECT 'summary' AS section_key, 1 AS sort_order
    UNION ALL SELECT 'experience', 2
    UNION ALL SELECT 'projects', 3
    UNION ALL SELECT 'skills', 4
    UNION ALL SELECT 'qualifications', 5
    UNION ALL SELECT 'testimonials', 6
    UNION ALL SELECT 'contact', 7
) s;

-- Explicit item backfill: EVERY existing item of every existing user gets an
-- INHERIT row in all three formats. user_skills.uuid is BINARY(16); MySQL's
-- BIN_TO_UUID renders the big-endian value Hibernate stores as the same
-- canonical UUID.toString() the application uses as the lookup key.
INSERT INTO presentation_item_visibility
    (user_id, item_type, item_uuid, website_visibility, brief_visibility, full_visibility)
SELECT e.user_id, 'EXPERIENCE', CAST(e.uuid AS CHAR(36)), 'INHERIT', 'INHERIT', 'INHERIT' FROM experiences e
UNION ALL
SELECT p.user_id, 'PROJECT', CAST(p.uuid AS CHAR(36)), 'INHERIT', 'INHERIT', 'INHERIT' FROM projects p
UNION ALL
SELECT us.user_id, 'USERSKILL', BIN_TO_UUID(us.uuid), 'INHERIT', 'INHERIT', 'INHERIT' FROM user_skills us
UNION ALL
SELECT q.user_id, 'QUALIFICATION', CAST(q.uuid AS CHAR(36)), 'INHERIT', 'INHERIT', 'INHERIT' FROM qualifications q
UNION ALL
SELECT t.user_id, 'TESTIMONIAL', CAST(t.uuid AS CHAR(36)), 'INHERIT', 'INHERIT', 'INHERIT' FROM testimonials t;
