#!/bin/bash
# Proves the masking pack on LOCAL clones of the dev databases (container school-postgres). Touches no Neon/production.
#   leak test (no original value survives), idempotence, determinism, and "fails closed" negative tests.
# usage: bash staging/scripts/test_mask_local.sh
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"; SQL="$HERE/../sql"
MODS="auth student academic attendance fee notification"
PG() { docker exec -i school-postgres psql -U postgres -v ON_ERROR_STOP=1 "$@"; }
pass=0; fail=0
ok()  { pass=$((pass+1)); printf 'PASS %s\n' "$1"; }
bad() { fail=$((fail+1)); printf 'FAIL %s\n' "$1"; }

# a bcrypt hash nobody knows (pgcrypto in a throw-away local database)
PG -q -d postgres -c "drop database if exists sms_hash_tmp" -c "create database sms_hash_tmp" >/dev/null
HASH=$(PG -d sms_hash_tmp -Atq -c "create extension pgcrypto" -c "select crypt(encode(gen_random_bytes(24),'hex'), gen_salt('bf',10))" | tail -1)
PG -q -d postgres -c "drop database sms_hash_tmp" >/dev/null
[ ${#HASH} -eq 60 ] && ok "generated an unusable bcrypt staging hash" || bad "hash generation"

clone() { # suffix
  for m in $MODS; do PG -q -d postgres -c "drop database if exists sms_${m}_$1" -c "create database sms_${m}_$1 template sms_${m}_db" >/dev/null; done; }
mask()  { # suffix module [scriptfile]  -> prints last line
  PG -d "sms_${2}_$1" -v staging_hash="$HASH" < "${3:-$SQL/mask_$2.sql}" 2>&1; }
digest() { for m in $MODS; do docker exec school-postgres pg_dump -U postgres --data-only --column-inserts sms_${m}_$1 | grep -vE '^(--|SET|SELECT pg_catalog|.restrict|.unrestrict)' | sort | md5sum | cut -c1-12; done | tr '\n' ' '; }

echo "== plant awkward rows (test clones only)"
clone t1
PG -q -d sms_student_t1 -c "insert into students(admission_number,name,class_name,school_id,is_active,contact_number,father_mobile_number,father_name,address,blood_group,photo,password_hash,phone_number,date_of_birth) values ('CANARY-ADM-1','Canary Kid','LKG',1,true,'+91 98765-43210','  ','Canary Father',' ','O+','data:image/png;base64,AAAA','\$2a\$10\$realhashrealhashrealhashrealhashrealhashrealhashre','9876543210','2016-03-15'),('CANARY-ADM-2','Blank Kid','LKG',1,true,null,null,null,null,null,null,null,null,null)"
PG -q -d sms_auth_t1 -c "insert into audit_log(action,actor_email,created_at,details,target_email,target_role,school_id) values ('X','Ghost.Admin@Real-School.org','2026-01-01','reset pw for jane.doe@gmail.com phone 9876543210','nobody@nowhere.example','PARENT',1)"
PG -q -d sms_attendance_t1 -c "insert into leave_requests(parent_id,reason,start_date,status,student_id,recorded_by,review_note,school_id,created_at) values (1,'fever and cough, call 9876543210 or mom@home.example','2026-01-05','PENDING',1,'Mrs. Real Teacher','see doctor note for Canary Kid',1,'2026-01-01')"

echo "== original sensitive values per module -> temp dir (local only, deleted at the end)"
ORIGD="$(mktemp -d)"
python -I "$HERE/leak_test.py" collect t1 "$ORIGD"

echo "== 1. mask all six databases"
for m in $MODS; do
  out=$(mask t1 $m); echo "$out" | grep -q "MASK_OK $m" && ok "mask_$m.sql ends MASK_OK" || { bad "mask_$m.sql"; echo "$out" | tail -5; }
done

echo "== 2. leak test: no ORIGINAL value may remain in ANY text column of ANY table"
python -I "$HERE/leak_test.py" check t1 "$ORIGD" && ok "no original value survives anywhere (all six databases)" || bad "ORIGINAL VALUES SURVIVED MASKING"
rm -rf "$ORIGD"

echo "== 3. idempotence: running the scripts again changes nothing"
d1=$(digest t1); for m in $MODS; do mask t1 $m >/dev/null; done; d2=$(digest t1)
[ "$d1" = "$d2" ] && ok "second run left every database byte-identical ($d1)" || bad "not idempotent: $d1 vs $d2"

echo "== 4. determinism: a second independent clone masks to the same result"
clone t2
PG -q -d sms_student_t2 -c "insert into students(admission_number,name,class_name,school_id,is_active,contact_number,father_mobile_number,father_name,address,blood_group,photo,password_hash,phone_number,date_of_birth) values ('CANARY-ADM-1','Canary Kid','LKG',1,true,'+91 98765-43210','  ','Canary Father',' ','O+','data:image/png;base64,AAAA','\$2a\$10\$realhashrealhashrealhashrealhashrealhashrealhashre','9876543210','2016-03-15'),('CANARY-ADM-2','Blank Kid','LKG',1,true,null,null,null,null,null,null,null,null,null)"
PG -q -d sms_auth_t2 -c "insert into audit_log(action,actor_email,created_at,details,target_email,target_role,school_id) values ('X','Ghost.Admin@Real-School.org','2026-01-01','reset pw for jane.doe@gmail.com phone 9876543210','nobody@nowhere.example','PARENT',1)"
PG -q -d sms_attendance_t2 -c "insert into leave_requests(parent_id,reason,start_date,status,student_id,recorded_by,review_note,school_id,created_at) values (1,'fever and cough, call 9876543210 or mom@home.example','2026-01-05','PENDING',1,'Mrs. Real Teacher','see doctor note for Canary Kid',1,'2026-01-01')"
for m in $MODS; do mask t2 $m >/dev/null; done
[ "$(digest t1)" = "$(digest t2)" ] && ok "two independent runs are identical" || bad "non-deterministic (ids/created_at differ?) $(digest t1) vs $(digest t2)"

echo "== 5. fails closed (the gates must stop the run and leave data UNMASKED)"
clone t3
PG -q -d sms_student_t3 -c "alter table students add column aadhaar_no varchar(20)"
out=$(mask t3 student); echo "$out" | grep -q "COVERAGE GATE FAILED.*aadhaar_no" && ok "new unclassified column aborts the run" || { bad "unclassified column not caught"; echo "$out" | tail -3; }
still=$(PG -d sms_student_t3 -Atq -c "select count(*) from students where name ~ '^Student [0-9]+\$'"); [ "$still" = "0" ] && ok "...and the data stayed untouched (rolled back)" || bad "partial masking left behind ($still)"
PG -q -d sms_fee_t3 -c "create table beneficiary_notes(id bigint, note text)"
out=$(mask t3 fee); echo "$out" | grep -q "unclassified table beneficiary_notes" && ok "new unclassified table aborts the run" || bad "unclassified table not caught"
T="$(mktemp)"; grep -v "photo = NULL," "$SQL/mask_student.sql" > "$T"
out=$(mask t3 student "$T" 2>&1 | sed 's/aadhaar.*//'); PG -q -d sms_student_t3 -c "alter table students drop column aadhaar_no"
out=$(mask t3 student "$T" 2>&1); echo "$out" | grep -q "ASSERT FAILED: students: photo present" && ok "a removed masking statement is caught by the assertions" || { bad "sabotaged script was NOT caught"; echo "$out" | tail -3; }
rm -f "$T"
PG -q -d sms_notification_t3 -c "update notifications set message = 'call 9123456789 now' where id = (select min(id) from notifications)" 2>/dev/null
T="$(mktemp)"; sed "s/UPDATE notifications SET message = 'Notification ' || id;/UPDATE notifications SET message = message;/" "$SQL/mask_notification.sql" > "$T"
out=$(mask t3 notification "$T" 2>&1); echo "$out" | grep -qE "SWEEP|ASSERT FAILED" && ok "generic sweep catches a phone number left in free text" || bad "sweep missed a phone number"
rm -f "$T"

echo "== cleanup"; for s in t1 t2 t3; do for m in $MODS; do PG -q -d postgres -c "drop database if exists sms_${m}_$s" >/dev/null; done; done
echo; echo "RESULT: $pass passed, $fail failed"; [ $fail -eq 0 ]
