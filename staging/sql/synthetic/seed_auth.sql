-- psql variables: unusable_hash, superadmin_hash, admin_hash, teacher_hash, parent_hash (bcrypt, from the orchestrator)
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM users) OR EXISTS (SELECT 1 FROM schools) THEN
    RAISE EXCEPTION 'auth database is not empty - the synthetic seed only runs on an empty (schema-only) database';
  END IF;
END $$;

INSERT INTO schools (id, active, name, plan_type, subscription_start, subscription_end, created_at) OVERRIDING SYSTEM VALUE VALUES
  (1, true, 'Synthetic School One', 'PAID',  current_date - 60, current_date + 365, now()),
  (2, true, 'Synthetic School Two', 'TRIAL', current_date - 10, current_date + 60,  now());

-- 1 super admin, 1 admin per school, 8 teachers (ids 4-11), parent users for students 1-10 and 81-90 (ids 101-110, 181-190)
INSERT INTO users (id, email, name, password, role, student_id, assigned_class, assigned_section, date_of_birth, school_id) OVERRIDING SYSTEM VALUE VALUES
  (1, 'staging.superadmin@staging.invalid', 'Synthetic Super Admin', :'superadmin_hash', 'SUPER_ADMIN', NULL, NULL, NULL, date '1980-01-01', NULL),
  (2, 'staging.admin1@staging.invalid',     'Synthetic Admin One',   :'admin_hash',      'ADMIN',       NULL, NULL, NULL, date '1980-01-01', 1),
  (3, 'staging.admin2@staging.invalid',     'Synthetic Admin Two',   :'unusable_hash',   'ADMIN',       NULL, NULL, NULL, date '1980-01-01', 2);

INSERT INTO users (id, email, name, password, role, student_id, assigned_class, assigned_section, date_of_birth, school_id) OVERRIDING SYSTEM VALUE
SELECT 3 + g, 'staging.teacher' || g || '@staging.invalid', 'Synthetic Teacher ' || g,
       CASE WHEN g = 1 THEN :'teacher_hash' ELSE :'unusable_hash' END, 'TEACHER', NULL,
       (ARRAY['LKG','UKG','Class 1','Class 2'])[1 + ((g - 1) % 4)], CASE WHEN g % 2 = 1 THEN 'A' ELSE 'B' END,
       date '1985-06-15', CASE WHEN g <= 4 THEN 1 ELSE 2 END
  FROM generate_series(1, 8) g;

INSERT INTO users (id, email, name, password, role, student_id, assigned_class, assigned_section, date_of_birth, school_id) OVERRIDING SYSTEM VALUE
SELECT 100 + s.id, '94000' || lpad(s.id::text, 5, '0'), s.name || ' (Parent)',
       CASE WHEN s.id = 1 THEN :'parent_hash' ELSE :'unusable_hash' END, 'PARENT', s.id, NULL, NULL, NULL, s.school_id
  FROM _stu s WHERE s.id <= 10 OR s.id BETWEEN 81 AND 90;

INSERT INTO audit_log (action, actor_email, created_at, details, target_email, target_role, school_id) VALUES
  ('CREATE_STAFF', 'staging.admin1@staging.invalid', now() - interval '3 day', 'Synthetic audit entry', 'staging.teacher1@staging.invalid', 'TEACHER', 1),
  ('CREATE_STAFF', 'staging.admin1@staging.invalid', now() - interval '2 day', 'Synthetic audit entry', 'staging.teacher2@staging.invalid', 'TEACHER', 1),
  ('DELETE_STAFF', 'staging.admin2@staging.invalid', now() - interval '1 day', 'Synthetic audit entry', 'staging.teacher5@staging.invalid', 'TEACHER', 2);

INSERT INTO feature_toggles (enabled, module_key, role, updated_at) VALUES (true, 'BOARD_RESULTS', 'PARENT', now());
INSERT INTO school_module_toggles (enabled, module_key, school_id, updated_at)
SELECT true, k, s, now() FROM unnest(ARRAY['VACANCIES','BILLING','BOARD_RESULTS']) k CROSS JOIN generate_series(1, 2) s;
