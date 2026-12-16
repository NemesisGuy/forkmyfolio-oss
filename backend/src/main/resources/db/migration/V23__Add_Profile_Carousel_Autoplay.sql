-- §27l: per-user preference — auto-rotate project hero carousels on the
-- public detail pages. Additive + nullable-safe default FALSE (opt-in;
-- existing portfolios keep today's static-first-image behaviour).

ALTER TABLE portfolio_profiles
    ADD COLUMN carousel_auto_rotate BOOLEAN NOT NULL DEFAULT FALSE;
