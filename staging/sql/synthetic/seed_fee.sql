DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM fees) OR EXISTS (SELECT 1 FROM payments) THEN
    RAISE EXCEPTION 'fee database is not empty - the synthetic seed only runs on an empty database';
  END IF;
END $$;

-- one annual bill per student; status by id: 3k -> PAID, 3k+1 -> PARTIAL (half), 3k+2 -> PENDING
INSERT INTO fees (student_id, student_name, admission_number, class_name, academic_year, description, total_amount, paid_amount, pending_amount,
                  status, term_fees1, term_fees2, term_fees3, exam_fees, bus_fees, due_date, created_at, updated_at, school_id)
SELECT st.id, st.name, st.admission_number, st.class_name, '2026-2027', 'Tuition fee', t.total,
       CASE st.id % 3 WHEN 0 THEN t.total WHEN 1 THEN t.total / 2 ELSE 0 END,
       CASE st.id % 3 WHEN 0 THEN 0 WHEN 1 THEN t.total - t.total / 2 ELSE t.total END,
       CASE st.id % 3 WHEN 0 THEN 'PAID' WHEN 1 THEN 'PARTIAL' ELSE 'PENDING' END,
       t.total / 3, t.total / 3, t.total - 2 * (t.total / 3), 0, 0, current_date + 30, now(), now(), st.school_id
  FROM _stu st CROSS JOIN LATERAL (SELECT (12000 + st.class_idx * 1500)::numeric AS total) t;

INSERT INTO payments (fee_id, student_id, amount_paid, payment_date, payment_method, note, created_at, school_id)
SELECT f.id, f.student_id, f.paid_amount, current_date - (f.student_id % 40)::int,
       CASE WHEN f.student_id % 2 = 0 THEN 'CASH' ELSE 'ONLINE' END, NULL, now(), f.school_id
  FROM fees f WHERE f.paid_amount > 0;

-- legacy-shaped rows with no school (the runner backfills them)
UPDATE fees SET school_id = NULL WHERE student_id IN (78, 79, 80);
UPDATE payments SET school_id = NULL WHERE student_id IN (78, 79, 80);
