-- Audit hill climb (§27d): categorized job-application notes so company
-- feedback / rejection reasons / interview debriefs are structured data,
-- not indistinguishable from general notes. Additive only; existing rows
-- default to GENERAL. V1..V16 are immutable.

ALTER TABLE job_application_notes
    ADD COLUMN category VARCHAR(32) NOT NULL DEFAULT 'GENERAL',
    ADD CONSTRAINT chk_note_category CHECK (category IN ('GENERAL','FEEDBACK','REJECTION','INTERVIEW'));
