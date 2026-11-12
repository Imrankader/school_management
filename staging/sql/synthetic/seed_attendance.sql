DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM attendance) OR EXISTS (SELECT 1 FROM leave_requests) THEN
    RAISE EXCEPTION 'attendance database is not empty - the synthetic seed only runs on an empty database';
  END IF;
END $$;

-- 10 days for students 1-40 and 81-100, and for teachers (user ids 4-11).
-- NOTE: no student_id column: the real production schema does not have the legacy attendance.student_id.
INSERT INTO attendance (date, status, person_id, person_type, school_id)
SELECT current_date - d, CASE WHEN (st.id + d) % 9 = 0 THEN 'ABSENT' ELSE 'PRESENT' END, st.id, 'STUDENT', st.school_id
  FROM _stu st CROSS JOIN generate_series(0, 9) d
 WHERE st.id <= 40 OR st.id BETWEEN 81 AND 100;

INSERT INTO attendance (date, status, person_id, person_type, school_id)
SELECT current_date - d, 'PRESENT', 3 + t, 'TEACHER', CASE WHEN t <= 4 THEN 1 ELSE 2 END
  FROM generate_series(1, 8) t CROSS JOIN generate_series(0, 9) d;

INSERT INTO holidays (date, name, description, holiday_type, school_id) VALUES
  (current_date + 10, 'Synthetic Holiday One',   'Synthetic holiday', 'PUBLIC', 1),
  (current_date + 20, 'Synthetic Holiday Two',   'Synthetic holiday', 'PUBLIC', 1),
  (current_date + 15, 'Synthetic Holiday Three', 'Synthetic holiday', 'PUBLIC', 2);

INSERT INTO leave_reasons (active, english_reason, tamil_meaning, school_id) VALUES
  (true, 'Synthetic reason A', 'Synthetic meaning A', NULL),
  (true, 'Synthetic reason B', 'Synthetic meaning B', NULL),
  (true, 'Synthetic reason C', 'Synthetic meaning C', 1),
  (true, 'Synthetic reason D', 'Synthetic meaning D', 2);

INSERT INTO leave_requests (parent_id, student_id, reason, start_date, end_date, status, session, recorded_by, review_note, created_at, school_id)
SELECT 100 + st.id, st.id, 'Synthetic leave reason', current_date - k, current_date - k, 'RECORDED', 'Morning Session', 'Synthetic Staff', NULL, now(), st.school_id
  FROM (VALUES (1, 1), (2, 2), (3, 3), (81, 1), (82, 2), (83, 3)) v(sid, k) JOIN _stu st ON st.id = v.sid;

INSERT INTO teacher_leave_requests (teacher_id, teacher_name, assigned_class, assigned_section, reason, start_date, end_date, status, created_at, school_id)
SELECT 3 + t, 'Synthetic Teacher ' || t, (ARRAY['LKG','UKG','Class 1','Class 2'])[1 + ((t - 1) % 4)], CASE WHEN t % 2 = 1 THEN 'A' ELSE 'B' END,
       'Synthetic leave reason', current_date - t, current_date - t, 'RECORDED', now(), CASE WHEN t <= 4 THEN 1 ELSE 2 END
  FROM unnest(ARRAY[1, 2, 5]) t;

-- legacy-shaped rows with no school (the runner backfills them)
UPDATE attendance SET school_id = NULL WHERE person_type = 'STUDENT' AND person_id IN (1, 2, 3) AND date = current_date - 9;
