-- Blog/article/write-up link for projects (audit §27f): additive column on
-- both project tables. V1..V17 are immutable.

ALTER TABLE projects
    ADD COLUMN blog_post_url VARCHAR(512) NULL;

ALTER TABLE additional_projects
    ADD COLUMN blog_post_url VARCHAR(512) NULL;
