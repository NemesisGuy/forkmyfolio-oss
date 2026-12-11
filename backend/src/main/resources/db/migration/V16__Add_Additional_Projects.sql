-- K2 (KNOWN_ISSUES §26b): lightweight "additional projects" overflow list
-- for Brief/Full exports and the public projects page. NEW migration only --
-- V1..V15 are immutable. Timestamps/boolean follow the V1 `projects` table
-- pattern (DATETIME(6)); visibility defaults on so existing owners' rows
-- (none yet) would show immediately.

CREATE TABLE additional_projects (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    uuid          CHAR(36) NOT NULL,
    user_id       BIGINT NOT NULL,
    name          VARCHAR(255) NOT NULL,
    summary       VARCHAR(500),
    tech_stack    VARCHAR(255),
    live_url      VARCHAR(512),
    repo_url      VARCHAR(512),
    display_order INT NOT NULL DEFAULT 0,
    visible       TINYINT(1) NOT NULL DEFAULT 1,
    created_at    DATETIME(6) NOT NULL,
    updated_at    DATETIME(6) NOT NULL,
    UNIQUE (uuid),
    CONSTRAINT fk_additional_projects_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_additional_projects_user_order (user_id, display_order)
);
