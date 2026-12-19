DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM notifications) THEN RAISE EXCEPTION 'notification database is not empty - the synthetic seed only runs on an empty database'; END IF;
END $$;

INSERT INTO notifications (audience, status, message, date, created_at, target_student_id, school_id)
SELECT (ARRAY['BOTH','STUDENTS','TEACHERS','ADMIN'])[1 + (g % 4)], 'SENT', 'Synthetic notification ' || g,
       current_date - g, now() - g * interval '1 hour',
       CASE WHEN g % 4 = 1 THEN ((g - 1) % 10) + 1 ELSE NULL END,
       CASE WHEN g % 2 = 0 THEN 1 ELSE 2 END
  FROM generate_series(1, 12) g;

-- legacy-shaped rows with no school (the runner backfills them)
UPDATE notifications SET school_id = NULL WHERE message IN ('Synthetic notification 11', 'Synthetic notification 12');
