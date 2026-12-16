-- Standardize existing non-null demo emails to lowercase @gmail.com.
-- Rerunnable and transactional; preserves NULLs, IDs, roles, and relationships.
-- Back up the database before executing.

BEGIN;

SET LOCAL lock_timeout = '5s';

LOCK TABLE
    aura_events."user",
    aura_events.client,
    aura_events.speaker
IN SHARE ROW EXCLUSIVE MODE;

-- 1. aura_events."user"
WITH candidates AS (
    SELECT
        user_id,
        lower(split_part(email, '@', 1)) || '@gmail.com' AS base_email,
        row_number() OVER (
            PARTITION BY lower(split_part(email, '@', 1))
            ORDER BY user_id
        ) AS rn
    FROM aura_events."user"
    WHERE email IS NOT NULL
)
UPDATE aura_events."user" u
SET email = CASE
    WHEN c.rn = 1 AND NOT EXISTS (
        SELECT 1 FROM aura_events."user" u2
        WHERE u2.user_id <> u.user_id AND lower(u2.email) = c.base_email
    ) THEN c.base_email
    ELSE lower(split_part(u.email, '@', 1)) || '.' || u.user_id || '@gmail.com'
END
FROM candidates c
WHERE u.user_id = c.user_id
  AND (u.email <> lower(u.email) OR lower(u.email) NOT LIKE '%@gmail.com');

-- 2. aura_events.client
WITH candidates AS (
    SELECT
        client_id,
        lower(split_part(email, '@', 1)) || '@gmail.com' AS base_email,
        row_number() OVER (
            PARTITION BY lower(split_part(email, '@', 1))
            ORDER BY client_id
        ) AS rn
    FROM aura_events.client
    WHERE email IS NOT NULL
)
UPDATE aura_events.client cl
SET email = CASE
    WHEN c.rn = 1 AND NOT EXISTS (
        SELECT 1 FROM aura_events.client cl2
        WHERE cl2.client_id <> cl.client_id AND lower(cl2.email) = c.base_email
    ) THEN c.base_email
    ELSE lower(split_part(cl.email, '@', 1)) || '.' || cl.client_id || '@gmail.com'
END
FROM candidates c
WHERE cl.client_id = c.client_id
  AND (cl.email <> lower(cl.email) OR lower(cl.email) NOT LIKE '%@gmail.com');

-- 3. aura_events.speaker
WITH candidates AS (
    SELECT
        speaker_id,
        lower(split_part(email, '@', 1)) || '@gmail.com' AS base_email,
        row_number() OVER (
            PARTITION BY lower(split_part(email, '@', 1))
            ORDER BY speaker_id
        ) AS rn
    FROM aura_events.speaker
    WHERE email IS NOT NULL
)
UPDATE aura_events.speaker s
SET email = CASE
    WHEN c.rn = 1 AND NOT EXISTS (
        SELECT 1 FROM aura_events.speaker s2
        WHERE s2.speaker_id <> s.speaker_id AND lower(s2.email) = c.base_email
    ) THEN c.base_email
    ELSE lower(split_part(s.email, '@', 1)) || '.' || s.speaker_id || '@gmail.com'
END
FROM candidates c
WHERE s.speaker_id = c.speaker_id
  AND (s.email <> lower(s.email) OR lower(s.email) NOT LIKE '%@gmail.com');

-- Verify all non-null emails are lowercase @gmail.com.
DO $$
DECLARE
    bad_count bigint;
BEGIN
    SELECT COUNT(*) INTO bad_count
    FROM (
        SELECT email FROM aura_events."user"
        UNION ALL
        SELECT email FROM aura_events.client
        UNION ALL
        SELECT email FROM aura_events.speaker
    ) t
    WHERE email IS NOT NULL
      AND (email <> lower(email) OR email NOT LIKE '%@gmail.com');

    IF bad_count > 0 THEN
        RAISE EXCEPTION 'Email standardization failed: % non-compliant rows.', bad_count;
    END IF;
END;
$$;

COMMIT;
