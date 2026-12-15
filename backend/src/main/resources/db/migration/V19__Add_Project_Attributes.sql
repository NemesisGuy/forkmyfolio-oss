-- Project attribute groups (audit §27f): lifecycle (status + period),
-- ownership/distribution (ownership + license), scale & quality
-- (users/tests/coverage/performance) and architecture note.
-- Additive + nullable throughout: existing rows simply have no attributes.
-- V1..V18 are immutable.

ALTER TABLE projects
    ADD COLUMN status VARCHAR(32) NULL,
    ADD COLUMN started_at DATE NULL,
    ADD COLUMN ended_at DATE NULL,
    ADD COLUMN license_type VARCHAR(32) NULL,
    ADD COLUMN license_url VARCHAR(512) NULL,
    ADD COLUMN ownership_type VARCHAR(32) NULL,
    ADD COLUMN active_users VARCHAR(64) NULL,
    ADD COLUMN test_count INT NULL,
    ADD COLUMN coverage_percent INT NULL,
    ADD COLUMN performance_note VARCHAR(512) NULL,
    ADD COLUMN architecture_note VARCHAR(512) NULL,
    ADD CONSTRAINT chk_project_status CHECK (status IS NULL OR status IN ('PLANNED','ONGOING','PROTOTYPE','BETA','COMPLETED','ARCHIVED')),
    ADD CONSTRAINT chk_project_license CHECK (license_type IS NULL OR license_type IN ('MIT','APACHE_2','GPL_V3','BSD','ISC','PROPRIETARY','ALL_RIGHTS_RESERVED','OTHER')),
    ADD CONSTRAINT chk_project_ownership CHECK (ownership_type IS NULL OR ownership_type IN ('PERSONAL','EMPLOYER','CLIENT','COMMUNITY')),
    ADD CONSTRAINT chk_project_coverage CHECK (coverage_percent IS NULL OR (coverage_percent >= 0 AND coverage_percent <= 100));

ALTER TABLE additional_projects
    ADD COLUMN status VARCHAR(32) NULL,
    ADD COLUMN started_at DATE NULL,
    ADD COLUMN ended_at DATE NULL,
    ADD COLUMN license_type VARCHAR(32) NULL,
    ADD COLUMN license_url VARCHAR(512) NULL,
    ADD COLUMN ownership_type VARCHAR(32) NULL,
    ADD COLUMN active_users VARCHAR(64) NULL,
    ADD COLUMN test_count INT NULL,
    ADD COLUMN coverage_percent INT NULL,
    ADD COLUMN performance_note VARCHAR(512) NULL,
    ADD COLUMN architecture_note VARCHAR(512) NULL,
    ADD CONSTRAINT chk_addl_project_status CHECK (status IS NULL OR status IN ('PLANNED','ONGOING','PROTOTYPE','BETA','COMPLETED','ARCHIVED')),
    ADD CONSTRAINT chk_addl_project_license CHECK (license_type IS NULL OR license_type IN ('MIT','APACHE_2','GPL_V3','BSD','ISC','PROPRIETARY','ALL_RIGHTS_RESERVED','OTHER')),
    ADD CONSTRAINT chk_addl_project_ownership CHECK (ownership_type IS NULL OR ownership_type IN ('PERSONAL','EMPLOYER','CLIENT','COMMUNITY')),
    ADD CONSTRAINT chk_addl_project_coverage CHECK (coverage_percent IS NULL OR (coverage_percent >= 0 AND coverage_percent <= 100));
