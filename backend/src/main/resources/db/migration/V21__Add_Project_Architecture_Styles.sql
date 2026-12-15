-- Architectural styles (§27h): multi-valued, comma-joined enum names.
-- Distinct from both the tech stack (skills) and the free-text
-- architecture_note detail. Additive + nullable. V1..V20 immutable.

ALTER TABLE projects
    ADD COLUMN architecture_styles VARCHAR(255) NULL;

ALTER TABLE additional_projects
    ADD COLUMN architecture_styles VARCHAR(255) NULL;
