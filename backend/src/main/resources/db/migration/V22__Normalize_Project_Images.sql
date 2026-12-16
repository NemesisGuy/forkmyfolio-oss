-- §27l: normalize project images into a proper one-to-many child table.
-- Previously image_url (VARCHAR(255) by JPA default) carried comma-joined
-- URLs for the multi-image carousel, capping projects at ~3 images.
-- Additive: new table + backfill split on comma/semicolon/newline (the same
-- separators the frontend parser accepts). projects.image_url is widened to
-- VARCHAR(4096) and kept as a compatibility shadow (joined projection the
-- app maintains on every write) so older builds/backups keep working.

CREATE TABLE project_images (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    uuid          VARCHAR(36)  NOT NULL,
    project_id    BIGINT       NOT NULL,
    url           VARCHAR(2048) NOT NULL,
    display_order INT          NOT NULL DEFAULT 0,
    UNIQUE (uuid),
    INDEX idx_project_images_project (project_id, display_order),
    FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE
);

ALTER TABLE projects MODIFY COLUMN image_url VARCHAR(4096) NULL;

INSERT INTO project_images (uuid, project_id, url, display_order)
WITH RECURSIVE norm AS (
    SELECT id AS pid,
           TRIM(REPLACE(REPLACE(REPLACE(image_url, ';', ','), CHAR(10), ','), CHAR(13), ',')) AS rest
    FROM projects
    WHERE image_url IS NOT NULL AND TRIM(image_url) <> ''
),
split (pid, url, rest, pos) AS (
    SELECT pid,
           TRIM(SUBSTRING_INDEX(rest, ',', 1)),
           CASE WHEN LOCATE(',', rest) > 0 THEN SUBSTRING(rest, LOCATE(',', rest) + 1) ELSE '' END,
           1
    FROM norm
    UNION ALL
    SELECT pid,
           TRIM(SUBSTRING_INDEX(rest, ',', 1)),
           CASE WHEN LOCATE(',', rest) > 0 THEN SUBSTRING(rest, LOCATE(',', rest) + 1) ELSE '' END,
           pos + 1
    FROM split
    WHERE rest <> ''
)
SELECT UUID(), pid, url, pos - 1 FROM split WHERE url <> '';
