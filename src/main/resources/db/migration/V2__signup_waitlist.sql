-- Automatic waitlist: each match has a capacity, and signups past it queue up.

ALTER TABLE matches ADD COLUMN IF NOT EXISTS capacity INTEGER NOT NULL DEFAULT 16;

ALTER TABLE match_signups ADD COLUMN IF NOT EXISTS status VARCHAR(20);
ALTER TABLE match_signups ADD COLUMN IF NOT EXISTS promoted_at TIMESTAMP(6);

UPDATE match_signups SET signed_up_at = now() WHERE signed_up_at IS NULL;
ALTER TABLE match_signups ALTER COLUMN signed_up_at SET NOT NULL;

-- Existing signups: the earliest `capacity` per match are confirmed, the rest wait.
UPDATE match_signups s
SET status = CASE WHEN ranked.rn <= ranked.capacity THEN 'CONFIRMED' ELSE 'WAITLISTED' END
FROM (
    SELECT ms.id,
           m.capacity,
           ROW_NUMBER() OVER (PARTITION BY ms.match_id ORDER BY ms.signed_up_at, ms.id) AS rn
    FROM match_signups ms
    JOIN matches m ON m.id = ms.match_id
) ranked
WHERE s.id = ranked.id AND s.status IS NULL;

ALTER TABLE match_signups ALTER COLUMN status SET NOT NULL;
ALTER TABLE match_signups
    ADD CONSTRAINT match_signups_status_check CHECK (status IN ('CONFIRMED', 'WAITLISTED'));

CREATE INDEX IF NOT EXISTS idx_match_signups_queue
    ON match_signups (match_id, status, signed_up_at, id);
