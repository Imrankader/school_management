-- psql variable: parent_hash. Students 1 (school 1) and 81 (school 2) are the dedicated staging parent logins.
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM students) THEN RAISE EXCEPTION 'student database is not empty - the synthetic seed only runs on an empty database'; END IF;
END $$;

INSERT INTO students (id, admission_number, name, class_name, section, school_id, is_active, gender, date_of_birth, joining_date,
                      father_name, mother_name, guardian_name, address, blood_group,
                      contact_number, father_mobile_number, mother_mobile_number, guardian_mobile_number, phone_number,
                      password_hash, parent_id, photo) OVERRIDING SYSTEM VALUE
SELECT s.id, s.admission_number, s.name, s.class_name, s.section, s.school_id, (s.id % 17 <> 0),
       CASE WHEN s.id % 2 = 0 THEN 'Female' ELSE 'Male' END,
       date '2012-01-01' + ((s.id * 37) % 2000), date '2026-06-01',
       'Synthetic Father ' || s.id, 'Synthetic Mother ' || s.id, NULL, 'Synthetic Address ' || s.id,
       (ARRAY['A+','B+','O+','AB+'])[1 + (s.id % 4)],
       '90000' || lpad(s.id::text, 5, '0'), '91000' || lpad(s.id::text, 5, '0'), '92000' || lpad(s.id::text, 5, '0'), NULL,
       '94000' || lpad(s.id::text, 5, '0'),
       CASE WHEN s.id IN (1, 81) THEN :'parent_hash' ELSE NULL END,
       CASE WHEN s.id <= 10 OR s.id BETWEEN 81 AND 90 THEN 100 + s.id ELSE NULL END, NULL
  FROM _stu s;

-- Legacy-shaped rows, to exercise the startup runners the way old production rows do:
UPDATE students SET school_id = NULL WHERE id IN (78, 79, 80);                         -- pre-multi-school rows (runner backfills them)
UPDATE students SET section = NULL, father_name = '', guardian_mobile_number = '   ' WHERE id = 120;  -- blank / missing fields
