-- Update phone validation to allow 7 to 10 digits.
-- Apply to the existing BCNF schema after backup and testing.
-- No application records are changed or deleted.

BEGIN;

SET LOCAL lock_timeout = '5s';

LOCK TABLE
    aura_events."user",
    aura_events.client,
    aura_events.speaker,
    aura_events.dj,
    aura_events.ticket
IN SHARE ROW EXCLUSIVE MODE;

CREATE OR REPLACE FUNCTION aura_events.valid_phone(value text)
RETURNS boolean
LANGUAGE sql IMMUTABLE STRICT AS $$
    SELECT value = aura_events.clean_text(value)
       AND value ~ '^[+]?[0-9 ()-]+$'
       AND char_length(
           regexp_replace(value, '[^0-9]', '', 'g')
       ) BETWEEN 7 AND 10
$$;

-- Verify existing records before committing.
DO $$
DECLARE
    invalid_count bigint;
BEGIN
    SELECT COUNT(*) INTO invalid_count
    FROM (
        SELECT phone FROM aura_events."user"
        UNION ALL
        SELECT phone FROM aura_events.client
        UNION ALL
        SELECT phone FROM aura_events.speaker
        UNION ALL
        SELECT phone FROM aura_events.dj
        UNION ALL
        SELECT buyer_phone FROM aura_events.ticket
    ) AS phones
    WHERE aura_events.valid_phone(phone) IS NOT TRUE;

    IF invalid_count > 0 THEN
        RAISE EXCEPTION
            'Migration aborted: % invalid phone records.',
            invalid_count;
    END IF;
END;
$$;

COMMIT;
