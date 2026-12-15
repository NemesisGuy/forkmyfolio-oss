-- Featured-project curation (§27g): when an owner marks some projects
-- featured, the public projects page shows those as full cards and the
-- rest as a compact link list. Additive flag; existing rows default 0
-- (= unfeatured, current all-cards behaviour). V1..V19 are immutable.

ALTER TABLE projects
    ADD COLUMN featured TINYINT(1) NOT NULL DEFAULT 0;
