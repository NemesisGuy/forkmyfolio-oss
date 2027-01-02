-- §27r: Brief FORMAT selects featured projects; detail level must stay
-- FULL unless the owner explicitly chose trimming. The global seed for
-- presentation.brief.mode was BRIEF (trimmed descriptions/bullets) —
-- flip existing rows to FULL. Explicit per-user overrides are untouched.

UPDATE settings
SET value = 'FULL',
    description = 'Detail level of the BRIEF presentation format: FULL shows featured projects in full; BRIEF additionally trims descriptions/bullets.'
WHERE name = 'presentation.brief.mode'
  AND (value IS NULL OR UPPER(TRIM(value)) = 'BRIEF');
