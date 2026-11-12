DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM exams) OR EXISTS (SELECT 1 FROM marks) OR EXISTS (SELECT 1 FROM subjects) THEN
    RAISE EXCEPTION 'academic database is not empty - the synthetic seed only runs on an empty database';
  END IF;
END $$;

INSERT INTO academic_classes (name, section, description, school_id)
SELECT c.name, 'A', NULL, s FROM _cls c CROSS JOIN generate_series(1, 2) s;

INSERT INTO subjects (name, code, description, class_id, school_id)
SELECT n, 'SUB' || k, NULL, NULL, s
  FROM unnest(ARRAY['Tamil','English','Mathematics','Science','Social Science']) WITH ORDINALITY AS t(n, k)
  CROSS JOIN generate_series(1, 2) s;

INSERT INTO exams (name, exam_date, total_marks, class_id, subject_id, school_id)
SELECT n, current_date + off, 100, NULL, NULL, s
  FROM (VALUES ('Quarterly', -90), ('Half Yearly', -45), ('Annual Exam', 30)) AS e(n, off)
  CROSS JOIN generate_series(1, 2) s;

-- two finished exams x five subjects for every student of the matching school
INSERT INTO marks (exam_id, student_id, admission_number, student_name, class_name, section, exam_name, subject_id, subject_name,
                   marks_obtained, max_marks, grade, remarks, school_id, created_at, updated_at)
SELECT e.id, st.id, st.admission_number, st.name, st.class_name, st.section, e.name, sb.id, sb.name,
       m.v, 100,
       CASE WHEN m.v >= 90 THEN 'A+' WHEN m.v >= 80 THEN 'A' WHEN m.v >= 70 THEN 'B+' WHEN m.v >= 60 THEN 'B' WHEN m.v >= 50 THEN 'C' ELSE 'F' END,
       NULL, st.school_id, now(), now()
  FROM _stu st
  JOIN exams e    ON e.school_id = st.school_id AND e.name IN ('Quarterly', 'Half Yearly')
  JOIN subjects sb ON sb.school_id = st.school_id
  CROSS JOIN LATERAL (SELECT (35 + ((st.id * 7 + sb.id * 13 + e.id * 5) % 65))::double precision AS v) m;

INSERT INTO board_results (academic_year, board, standard, student_id, student_name, admission_number, total_marks,
                           school_id, area, pincode, school_name, school_phone, photo, created_at, updated_at)
SELECT '2026-2027', 'STATE_BOARD', 'X', st.id, st.name, st.admission_number, (300 + (st.id * 3) % 150)::double precision,
       st.school_id, 'Synthetic Area', '600000', 'Synthetic School One', NULL, NULL, now(), now()
  FROM _stu st WHERE st.class_name = 'Class 10' AND st.school_id = 1;

INSERT INTO board_result_subjects (board_result_id, subject_name, marks)
SELECT b.id, n, (60 + (b.id * 11 + k * 7) % 40)::double precision
  FROM board_results b CROSS JOIN unnest(ARRAY['Tamil','English','Mathematics']) WITH ORDINALITY AS t(n, k);

INSERT INTO class_schedule (class_name, section, day_of_week, period_number, subject_name, teacher_name, start_time, end_time, block, schedule_date, school_id)
SELECT c.name, 'A', d, p, (ARRAY['Tamil','English','Mathematics'])[p], 'Synthetic Teacher ' || p,
       time '09:00' + (p - 1) * interval '1 hour', time '09:45' + (p - 1) * interval '1 hour', 'A', NULL, 1
  FROM _cls c, unnest(ARRAY['MONDAY','TUESDAY']) d, generate_series(1, 3) p
 WHERE c.idx <= 3;

INSERT INTO homework (class_name, section, title, description, due_date, subject_id, school_id, created_at)
SELECT c.name, 'A', 'Synthetic homework - ' || c.name, 'Synthetic description', current_date + 7, NULL, s, now()
  FROM _cls c CROSS JOIN generate_series(1, 2) s;

INSERT INTO academic_seed_markers (school_id, seeded_at) VALUES (1, now()), (2, now());
