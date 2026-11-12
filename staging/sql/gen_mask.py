"""Generates staging/sql/mask_<module>.sql. One transaction per module: coverage gate -> masking -> assertions.
Masked values are pure functions of the row id, so the same student has the same masked identity in all six databases,
and re-running the script changes nothing (idempotent)."""
import pathlib, re, textwrap

OUT = pathlib.Path(__file__).resolve().parent
OUT.mkdir(parents=True, exist_ok=True)

# class codes: M = masked/cleared here, S = safe structural text kept, D = operational date kept, MD = date generalised here
PH = lambda prefix, col, extra="": f"CASE WHEN {col} IS NULL OR btrim({col}) = '' THEN {col} ELSE '{prefix}' || lpad((id % 100000)::text, 5, '0') END"

MODULES = {
"auth": dict(
  cls={
   "audit_log": dict(action="S", actor_email="M", details="M", target_email="M", target_role="S"),
   "feature_toggles": dict(module_key="S", role="S"),
   "school_module_toggles": dict(module_key="S"),
   "schools": dict(name="M", plan_type="S", subscription_end="D", subscription_start="D"),
   "users": dict(assigned_class="S", assigned_section="S", email="M", name="M", password="M", role="S", date_of_birth="MD"),
   "vacancies": dict(department="S", description="M", status="S", title="M", posted_date="D"),
  },
  mask="""
-- audit_log first: it maps old e-mails to user ids, so it must run before users.email is replaced.
-- (idempotent: on a second run both sides are already 'user<id>@staging.invalid')
UPDATE audit_log a SET actor_email  = COALESCE((SELECT 'user' || u.id || '@staging.invalid' FROM users u WHERE lower(u.email) = lower(a.actor_email)  LIMIT 1), 'unknown' || a.id || '@staging.invalid');
UPDATE audit_log a SET target_email = COALESCE((SELECT 'user' || u.id || '@staging.invalid' FROM users u WHERE lower(u.email) = lower(a.target_email) LIMIT 1), 'unknown' || a.id || '@staging.invalid') WHERE a.target_email IS NOT NULL;
UPDATE audit_log SET details = 'masked' WHERE details IS NOT NULL;
UPDATE users SET
  name  = CASE role WHEN 'PARENT' THEN 'Parent ' WHEN 'ADMIN' THEN 'Admin ' WHEN 'TEACHER' THEN 'Teacher ' WHEN 'SUPER_ADMIN' THEN 'Super Admin ' ELSE 'User ' END || id,
  email = 'user' || id || '@staging.invalid',
  password = :'staging_hash',
  date_of_birth = CASE WHEN date_of_birth IS NULL THEN NULL ELSE make_date(extract(year FROM date_of_birth)::int, 7, 1) END;
UPDATE schools SET name = 'Staging School ' || id;
UPDATE vacancies SET title = 'Vacancy ' || id, description = CASE WHEN description IS NULL THEN NULL ELSE 'Vacancy description (masked)' END;
""",
  asserts=[
   ("users: name not masked", "SELECT count(*) FROM users WHERE name !~ '^(Parent|Admin|Teacher|Super Admin|User) [0-9]+$'"),
   ("users: email not masked", "SELECT count(*) FROM users WHERE email !~ '^user[0-9]+@staging\\.invalid$'"),
   ("users: password not the staging hash", "SELECT count(*) FROM users WHERE password <> :'staging_hash'"),
   ("users: birth date not generalised", "SELECT count(*) FROM users WHERE date_of_birth IS NOT NULL AND (extract(month FROM date_of_birth) <> 7 OR extract(day FROM date_of_birth) <> 1)"),
   ("audit_log: e-mail not masked", "SELECT count(*) FROM audit_log WHERE actor_email !~ '@staging\\.invalid$' OR (target_email IS NOT NULL AND target_email !~ '@staging\\.invalid$')"),
   ("audit_log: details not cleared", "SELECT count(*) FROM audit_log WHERE details IS NOT NULL AND details <> 'masked'"),
   ("schools: name not masked", "SELECT count(*) FROM schools WHERE name !~ '^Staging School [0-9]+$'"),
  ]),
"student": dict(
  cls={
   "students": dict(address="M", admission_number="M", blood_group="M", class_name="S", contact_number="M", date_of_birth="MD",
                    father_name="M", gender="S", mother_name="M", name="M", section="S", father_mobile_number="M",
                    guardian_mobile_number="M", guardian_name="M", joining_date="D", mother_mobile_number="M",
                    password_hash="M", phone_number="M", photo="M"),
  },
  mask=f"""
UPDATE students SET
  name = 'Student ' || id,
  admission_number = 'ADM' || lpad((id % 100000)::text, 5, '0'),
  address = CASE WHEN address IS NULL OR btrim(address) = '' THEN address ELSE 'Address ' || id END,
  father_name   = CASE WHEN father_name   IS NULL OR btrim(father_name)   = '' THEN father_name   ELSE 'Father of Student '   || id END,
  mother_name   = CASE WHEN mother_name   IS NULL OR btrim(mother_name)   = '' THEN mother_name   ELSE 'Mother of Student '   || id END,
  guardian_name = CASE WHEN guardian_name IS NULL OR btrim(guardian_name) = '' THEN guardian_name ELSE 'Guardian of Student ' || id END,
  contact_number         = {PH('90000','contact_number')},
  father_mobile_number   = {PH('91000','father_mobile_number')},
  mother_mobile_number   = {PH('92000','mother_mobile_number')},
  guardian_mobile_number = {PH('93000','guardian_mobile_number')},
  phone_number           = {PH('94000','phone_number')},
  photo = NULL,
  password_hash = CASE WHEN password_hash IS NULL OR btrim(password_hash) = '' THEN password_hash ELSE :'staging_hash' END,
  blood_group = CASE WHEN blood_group IS NULL OR btrim(blood_group) = '' THEN blood_group
                     ELSE (ARRAY['A+','B+','O+','AB+','A-','B-','O-','AB-'])[1 + (id % 8)::int] END,
  date_of_birth = CASE WHEN date_of_birth IS NULL THEN NULL ELSE make_date(extract(year FROM date_of_birth)::int, 7, 1) END;
""",
  asserts=[
   ("students: name", "SELECT count(*) FROM students WHERE name !~ '^Student [0-9]+$'"),
   ("students: admission_number", "SELECT count(*) FROM students WHERE admission_number !~ '^ADM[0-9]{5}$'"),
   ("students: address/parent names", "SELECT count(*) FROM students WHERE (address IS NOT NULL AND address <> '' AND address !~ '^Address [0-9]+$') OR (father_name IS NOT NULL AND father_name <> '' AND father_name !~ '^Father of Student [0-9]+$') OR (mother_name IS NOT NULL AND mother_name <> '' AND mother_name !~ '^Mother of Student [0-9]+$') OR (guardian_name IS NOT NULL AND guardian_name <> '' AND guardian_name !~ '^Guardian of Student [0-9]+$')"),
   ("students: phone columns", "SELECT count(*) FROM students WHERE (coalesce(contact_number,'') <> '' AND contact_number !~ '^90000[0-9]{5}$') OR (coalesce(father_mobile_number,'') <> '' AND father_mobile_number !~ '^91000[0-9]{5}$') OR (coalesce(mother_mobile_number,'') <> '' AND mother_mobile_number !~ '^92000[0-9]{5}$') OR (coalesce(guardian_mobile_number,'') <> '' AND guardian_mobile_number !~ '^93000[0-9]{5}$') OR (coalesce(phone_number,'') <> '' AND phone_number !~ '^94000[0-9]{5}$')"),
   ("students: photo present", "SELECT count(*) FROM students WHERE photo IS NOT NULL"),
   ("students: real password hash", "SELECT count(*) FROM students WHERE coalesce(password_hash,'') <> '' AND password_hash <> :'staging_hash'"),
   ("students: birth date not generalised", "SELECT count(*) FROM students WHERE date_of_birth IS NOT NULL AND (extract(month FROM date_of_birth) <> 7 OR extract(day FROM date_of_birth) <> 1)"),
   ("students: blood group not synthetic", "SELECT count(*) FROM students WHERE coalesce(blood_group,'') <> '' AND blood_group <> (ARRAY['A+','B+','O+','AB+','A-','B-','O-','AB-'])[1 + (id % 8)::int]"),
  ]),
"academic": dict(
  cls={
   "academic_classes": dict(description="M", name="S", section="S"),
   "academic_seed_markers": dict(),
   "board_result_subjects": dict(subject_name="S"),
   "board_results": dict(academic_year="S", admission_number="M", area="M", board="S", photo="M", pincode="M", school_name="M",
                         school_phone="M", standard="S", student_name="M"),
   "class_schedule": dict(block="S", class_name="S", day_of_week="S", section="S", subject_name="S", teacher_name="M", schedule_date="D"),
   "exams": dict(name="S", exam_date="D"),
   "homework": dict(class_name="S", description="M", section="S", title="M", due_date="D"),
   "marks": dict(admission_number="M", class_name="S", exam_name="S", grade="S", remarks="M", section="S", student_name="M", subject_name="S"),
   "subjects": dict(code="S", description="M", name="S"),
  },
  mask=f"""
UPDATE academic_classes SET description = NULL;
UPDATE subjects SET description = NULL;
UPDATE homework SET title = 'Homework ' || id, description = CASE WHEN description IS NULL THEN NULL ELSE 'Homework description (masked)' END;
UPDATE marks SET student_name = 'Student ' || student_id, admission_number = CASE WHEN admission_number IS NULL OR btrim(admission_number) = '' THEN admission_number ELSE 'ADM' || lpad((student_id % 100000)::text, 5, '0') END, remarks = NULL;
UPDATE board_results SET
  student_name = CASE WHEN student_name IS NULL OR btrim(student_name) = '' THEN student_name WHEN student_id IS NOT NULL THEN 'Student ' || student_id ELSE 'Board Student ' || id END,
  admission_number = CASE WHEN admission_number IS NULL OR btrim(admission_number) = '' THEN admission_number WHEN student_id IS NOT NULL THEN 'ADM' || lpad((student_id % 100000)::text, 5, '0') ELSE 'BRADM' || lpad((id % 100000)::text, 5, '0') END,
  photo = NULL,
  school_name = CASE WHEN school_name IS NULL OR btrim(school_name) = '' THEN school_name ELSE 'Staging School' END,
  school_phone = {PH('95000','school_phone')},
  area = CASE WHEN area IS NULL OR btrim(area) = '' THEN area ELSE 'Area' END,
  pincode = CASE WHEN pincode IS NULL OR btrim(pincode) = '' THEN pincode ELSE '600000' END;
-- one pseudonym per distinct teacher name: 'Teacher <smallest id of that name>' (stable on re-run, not reversible)
UPDATE class_schedule c SET teacher_name = 'Teacher ' || g.first_id
  FROM (SELECT teacher_name AS nm, min(id) AS first_id FROM class_schedule WHERE teacher_name IS NOT NULL AND btrim(teacher_name) <> '' GROUP BY teacher_name) g
 WHERE c.teacher_name = g.nm;
""",
  asserts=[
   ("marks: student_name/admission/remarks", "SELECT count(*) FROM marks WHERE student_name !~ '^Student [0-9]+$' OR (coalesce(admission_number,'') <> '' AND admission_number !~ '^ADM[0-9]{5}$') OR remarks IS NOT NULL"),
   ("board_results: identity columns", "SELECT count(*) FROM board_results WHERE (coalesce(student_name,'') <> '' AND student_name !~ '^(Student|Board Student) [0-9]+$') OR (coalesce(admission_number,'') <> '' AND admission_number !~ '^(ADM|BRADM)[0-9]{5}$') OR photo IS NOT NULL OR (coalesce(school_name,'') <> '' AND school_name <> 'Staging School') OR (coalesce(school_phone,'') <> '' AND school_phone !~ '^95000[0-9]{5}$') OR (coalesce(area,'') <> '' AND area <> 'Area') OR (coalesce(pincode,'') <> '' AND pincode <> '600000')"),
   ("class_schedule: teacher_name", "SELECT count(*) FROM class_schedule WHERE coalesce(teacher_name,'') <> '' AND teacher_name !~ '^Teacher [0-9]+$'"),
   ("homework/subjects/classes: free text", "SELECT (SELECT count(*) FROM homework WHERE title !~ '^Homework [0-9]+$' OR (description IS NOT NULL AND description <> 'Homework description (masked)')) + (SELECT count(*) FROM subjects WHERE description IS NOT NULL) + (SELECT count(*) FROM academic_classes WHERE description IS NOT NULL)"),
  ]),
"attendance": dict(
  cls={
   "attendance": dict(person_type="S", status="S", date="D"),
   "holidays": dict(description="S", holiday_type="S", name="S", date="D"),
   "leave_reasons": dict(english_reason="S", tamil_meaning="S"),
   "leave_requests": dict(reason="M", recorded_by="M", review_note="M", session="S", status="S", end_date="D", start_date="D"),
   "teacher_leave_requests": dict(assigned_class="S", assigned_section="S", reason="M", status="S", teacher_name="M", end_date="D", start_date="D"),
  },
  mask="""
UPDATE leave_requests SET reason = 'Leave reason (masked)', review_note = NULL, recorded_by = CASE WHEN recorded_by IS NULL OR btrim(recorded_by) = '' THEN recorded_by ELSE 'Staff' END;
UPDATE teacher_leave_requests SET reason = 'Leave reason (masked)', teacher_name = 'Teacher ' || teacher_id;
""",
  asserts=[
   ("leave_requests: free text", "SELECT count(*) FROM leave_requests WHERE reason <> 'Leave reason (masked)' OR review_note IS NOT NULL OR (coalesce(recorded_by,'') <> '' AND recorded_by <> 'Staff')"),
   ("teacher_leave_requests: name/reason", "SELECT count(*) FROM teacher_leave_requests WHERE reason <> 'Leave reason (masked)' OR teacher_name !~ '^Teacher [0-9]+$'"),
  ]),
"fee": dict(
  cls={
   "fees": dict(academic_year="S", admission_number="M", class_name="S", description="M", status="S", student_name="M", due_date="D"),
   "payments": dict(note="M", payment_method="S", payment_date="D"),
  },
  mask="""
UPDATE fees SET student_name = 'Student ' || student_id,
  admission_number = CASE WHEN admission_number IS NULL OR btrim(admission_number) = '' THEN admission_number ELSE 'ADM' || lpad((student_id % 100000)::text, 5, '0') END,
  description = CASE WHEN description IS NULL THEN NULL ELSE 'Fee description (masked)' END;
UPDATE payments SET note = NULL;
""",
  asserts=[
   ("fees: identity/free text", "SELECT count(*) FROM fees WHERE student_name !~ '^Student [0-9]+$' OR (coalesce(admission_number,'') <> '' AND admission_number !~ '^ADM[0-9]{5}$') OR (description IS NOT NULL AND description <> 'Fee description (masked)')"),
   ("payments: note", "SELECT count(*) FROM payments WHERE note IS NOT NULL"),
  ]),
"notification": dict(
  cls={
   "notifications": dict(audience="S", message="M", status="S", date="D"),
  },
  mask="UPDATE notifications SET message = 'Notification ' || id;\n",
  asserts=[
   ("notifications: message", "SELECT count(*) FROM notifications WHERE message !~ '^Notification [0-9]+$'"),
  ]),
}

TEXT_TYPES = "'character varying','text','character','bytea','json','jsonb','xml','ARRAY','USER-DEFINED'"


def render(module, spec):
    vals = []
    for t, cols in spec["cls"].items():
        if not cols:
            vals.append(f"  ('{t}', '*', 'TABLE')")
        for c, k in cols.items():
            vals.append(f"  ('{t}', '{c}', '{k}')")
    def _blank_safe(q):
        # "non-blank" must mean btrim(...) <> '' everywhere, exactly like the masking rule (a lone space is not PII)
        q = re.sub(r"coalesce\((\w+),''\) <> ''", r"btrim(coalesce(\1,'')) <> ''", q)
        q = re.sub(r"\((\w+) IS NOT NULL AND \1 <> '' AND", r"(btrim(coalesce(\1,'')) <> '' AND", q)
        return q

    # psql does not interpolate :'var' inside dollar-quoted text, so assertions read the hash from a temp table
    asserts =",\n".join(f"  ($l${a}$l$, $q${_blank_safe(q).replace(chr(58) + chr(39) + 'staging_hash' + chr(39), '(SELECT hash FROM _h)')}$q$)" for a, q in spec["asserts"])
    return f"""\\set ON_ERROR_STOP on
-- staging/sql/mask_{module}.sql  (GENERATED by gen_mask.py; edit staging/sql/gen_mask.py, not this file)
-- Usage: psql -v ON_ERROR_STOP=1 -v staging_hash='<bcrypt hash nobody knows>' -f mask_{module}.sql "<STAGING url, never production>"
-- One transaction: if the coverage gate or any assertion fails everything rolls back and the data is still UNMASKED,
-- so no application may be started against it until this script ends with MASK_OK.
BEGIN;

-- 1. COVERAGE GATE ---------------------------------------------------------------------------------------------
-- Every table, and every text-like or date column, must be classified here (M masked, S safe text kept,
-- D operational date kept, MD date generalised). Anything new or unexpected aborts the run.
CREATE TEMP TABLE _cls(tbl text, col text, cls text) ON COMMIT DROP;
INSERT INTO _cls VALUES
{",\n".join(vals)};

DO $gate$
DECLARE r record; missing text := '';
BEGIN
  FOR r IN SELECT table_name FROM information_schema.tables t
            WHERE table_schema = 'public' AND table_type = 'BASE TABLE'
              AND NOT EXISTS (SELECT 1 FROM _cls c WHERE c.tbl = t.table_name) LOOP
    missing := missing || ' [unclassified table ' || r.table_name || ']';
  END LOOP;
  FOR r IN SELECT table_name, column_name FROM information_schema.columns k
            WHERE table_schema = 'public'
              AND (data_type IN ({TEXT_TYPES}) OR data_type = 'date')
              AND NOT EXISTS (SELECT 1 FROM _cls c WHERE c.tbl = k.table_name AND c.col = k.column_name)
              AND EXISTS (SELECT 1 FROM information_schema.tables t WHERE t.table_schema='public' AND t.table_name = k.table_name AND t.table_type='BASE TABLE') LOOP
    missing := missing || ' [unclassified column ' || r.table_name || '.' || r.column_name || ']';
  END LOOP;
  IF missing <> '' THEN RAISE EXCEPTION 'COVERAGE GATE FAILED:%', missing; END IF;
  RAISE NOTICE 'coverage gate passed for {module}';
END $gate$;

-- 2. MASKING ---------------------------------------------------------------------------------------------------
CREATE TEMP TABLE _h(hash text) ON COMMIT DROP;
INSERT INTO _h VALUES (:'staging_hash');
{spec["mask"].strip()}

-- 3. ASSERTIONS (every count must be 0) ------------------------------------------------------------------------
CREATE TEMP TABLE _chk(name text, q text) ON COMMIT DROP;
INSERT INTO _chk VALUES
{asserts};

DO $assert$
DECLARE c record; n bigint; bad bigint := 0;
BEGIN
  FOR c IN SELECT * FROM _chk LOOP
    EXECUTE c.q INTO n;
    IF n <> 0 THEN bad := bad + n; RAISE WARNING 'ASSERT FAILED: % -> % row(s)', c.name, n; END IF;
  END LOOP;
  IF bad <> 0 THEN RAISE EXCEPTION 'ASSERTIONS FAILED for {module}: % violating row(s)', bad; END IF;
END $assert$;

-- 4. GENERIC SWEEP over EVERY text column of EVERY table: no e-mail outside @staging.invalid and no 10+ digit run
--    (phone/Aadhaar-like) other than the synthetic phone pattern, whatever the column is called.
DO $sweep$
DECLARE r record; n bigint; bad bigint := 0;
BEGIN
  FOR r IN SELECT table_name AS t, column_name AS c FROM information_schema.columns
            WHERE table_schema = 'public' AND data_type IN ('character varying','text','character') LOOP
    EXECUTE format($f$SELECT count(*) FROM public.%I WHERE %I ~ '@' AND %I !~ '@staging\\.invalid$'$f$, r.t, r.c, r.c) INTO n;
    IF n <> 0 THEN bad := bad + n; RAISE WARNING 'SWEEP e-mail-like value in %.% (% rows)', r.t, r.c, n; END IF;
    EXECUTE format($f$SELECT count(*) FROM public.%I WHERE %I ~ '[0-9]{{10,}}' AND %I !~ '^9[0-5]000[0-9]{{5}}$' AND %I !~ '^\\$2[aby]\\$'$f$, r.t, r.c, r.c, r.c) INTO n;
    IF n <> 0 THEN bad := bad + n; RAISE WARNING 'SWEEP long digit run in %.% (% rows)', r.t, r.c, n; END IF;
  END LOOP;
  IF bad <> 0 THEN RAISE EXCEPTION 'SWEEP FAILED for {module}: % row(s)', bad; END IF;
END $sweep$;

COMMIT;
SELECT 'MASK_OK {module}' AS result;
"""


for m, spec in MODULES.items():
    (OUT / f"mask_{m}.sql").write_text(render(m, spec), encoding="utf-8", newline="\n")
print("generated", sorted(p.name for p in OUT.glob("mask_*.sql")))
