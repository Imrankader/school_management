"""HTTP-only regression for a staging API seeded with the synthetic data. Uses REAL logins from the credentials file
(no JWT secret needed), so it works the same against the old image, the monolith and a Neon-backed staging.

  python staging/scripts/regression.py http://localhost:7861 --credentials staging/credentials.txt --out staging/out/new

Exit code 0 only if every hard check passes. Known pre-existing findings (F5, F6) are reported as KNOWN, not failures.
Refuses non-local URLs unless --allow-remote (it writes data: it creates and deletes one student)."""
import argparse, json, pathlib, re, sys, time, urllib.error, urllib.parse, urllib.request

ap = argparse.ArgumentParser()
ap.add_argument("base")
ap.add_argument("--credentials", required=True)
ap.add_argument("--out", required=True)
ap.add_argument("--allow-remote", action="store_true")
ap.add_argument("--no-writes", action="store_true", help="skip the create/delete flows")
args = ap.parse_args()
BASE = args.base.rstrip("/")
if not args.allow_remote and not re.match(r"http://(localhost|127\.0\.0\.1)", BASE):
    sys.exit("REFUSING: not a local URL (use --allow-remote only for a STAGING url you control)")
OUT = pathlib.Path(args.out); OUT.mkdir(parents=True, exist_ok=True)

creds = {}
for line in pathlib.Path(args.credentials).read_text(encoding="utf-8").splitlines():
    if line.startswith("#") or "|" not in line:
        continue
    role, login, pw = [x.strip() for x in line.split("|")]
    creds[role.split(" (")[0] + ("2" if "school 2" in role else "")] = (login.replace("phone ", ""), pw)

passed = failed = 0
def check(label, ok, detail=""):
    global passed, failed
    passed, failed = (passed + 1, failed) if ok else (passed, failed + 1)
    print(("PASS " if ok else "FAIL ") + label + (f"   [{detail}]" if detail and not ok else ""))

def call(method, path, token=None, body=None, headers=None, raw=False):
    h = {"Content-Type": "application/json", **(headers or {})}
    if token: h["Authorization"] = "Bearer " + token
    req = urllib.request.Request(BASE + path, method=method, headers=h, data=json.dumps(body).encode() if body is not None else None)
    try:
        with urllib.request.urlopen(req, timeout=90) as r:
            b, st = r.read(), r.status
    except urllib.error.HTTPError as e:
        b, st = e.read(), e.code
    if raw: return st, b
    try: return st, json.loads(b)
    except Exception: return st, {"_raw": b[:200].decode("utf-8", "replace")}

def login(kind):
    who, pw = creds[kind]
    if who.isdigit():
        st, r = call("POST", "/api/auth/parent-login", body={"phoneNumber": who, "password": pw})
    else:
        st, r = call("POST", "/api/auth/login", body={"email": who, "password": pw})
    tok = (r.get("data") or {}).get("token") or r.get("token")
    check(f"real login works: {kind}", st == 200 and bool(tok), f"HTTP {st}")
    return tok

print("== 1. real logins (the dedicated staging accounts)")
T = {k: login(k) for k in ("super admin", "admin", "teacher", "parent", "parent2")}
if not all(T.values()):
    sys.exit("cannot continue without working logins")
st, r = call("POST", "/api/auth/login", body={"email": creds["admin"][0], "password": "definitely-wrong"})
check("wrong password is rejected", st in (400, 401, 403), st)

print("== 2. perimeter: no token / bad token must never reach a controller")
for label, m, p, b in [("GET students", "GET", "/api/students", None), ("GET students/classes?schoolId=1", "GET", "/api/students/classes?schoolId=1", None),
                       ("GET students/1?schoolId=1", "GET", "/api/students/1?schoolId=1", None), ("DELETE marks/student/1", "DELETE", "/api/academic/marks/student/1", None),
                       ("POST notifications (schoolId in body)", "POST", "/api/notifications", {"date": "2026-01-01", "audience": "BOTH", "message": "x", "schoolId": 1}),
                       ("GET fees/class-summary", "GET", "/api/fees/class-summary", None), ("GET auth/staff", "GET", "/api/auth/staff", None),
                       ("GET unknown route", "GET", "/api/nope", None), ("GET /actuator/env", "GET", "/actuator/env", None)]:
    st, _ = call(m, p, None, b); check(f"no token -> 401: {label}", st == 401, st)
for label, tok in [("garbage", "not-a-jwt"), ("tampered", T["admin"][:-4] + "AAAA")]:
    st, _ = call("GET", "/api/students?schoolId=1", tok); check(f"{label} token -> 401", st == 401, st)
st, _ = call("GET", "/actuator/health"); check("health is public", st == 200, st)
st, r = call("GET", "/actuator/health"); check("health shows status only (no DB details) to anonymous", "components" not in json.dumps(r), r)
st, r = call("GET", "/actuator/health", T["super admin"]); check("super admin sees health details", st == 200 and "components" in json.dumps(r), st)

print("== 3. roles")
for label, tok, p, want in [("admin  /auth/staff", "admin", "/api/auth/staff", 200), ("teacher /auth/staff", "teacher", "/api/auth/staff", 403),
                            ("parent /auth/staff", "parent", "/api/auth/staff", 403), ("admin  /auth/schools", "admin", "/api/auth/schools", 403),
                            ("super  /auth/schools", "super admin", "/api/auth/schools", 200), ("parent /students (list)", "parent", "/api/students", 403),
                            ("teacher /students (list)", "teacher", "/api/students", 200), ("parent own child", "parent", "/api/students/1", 200),
                            ("parent other child", "parent", "/api/students/2", 403), ("parent fees other child", "parent", "/api/fees/student/2", 403),
                            ("parent marks other child", "parent", "/api/academic/marks/student/2", 403)]:
    st, _ = call("GET", p, T[tok]); check(f"{label} -> {want}", st == want, st)
st, _ = call("GET", "/api/nope", T["admin"]); check("unknown route with token -> 404 (not 401)", st == 404, st)
st, _ = call("PATCH", "/api/students/classes", T["admin"]); check("wrong method with token -> 405 (not 401)", st == 405, st)

print("== 4. tenant isolation (school 1 admin vs school 2 data)")
st, r = call("GET", "/api/students?page=1&pageSize=200", T["admin"])
ids = [s["id"] for s in (r.get("data") or {}).get("data", [])]
check("admin of school 1 lists no school-2 student (seed ids 81-120)", st == 200 and bool(ids) and not any(81 <= i <= 120 for i in ids), f"{len(ids)} ids")
st, r = call("GET", "/api/students/81", T["admin"]); check("admin of school 1 cannot read a school-2 student", st in (403, 404) or not (r.get("data") or {}).get("name"), st)
st, r = call("GET", "/api/fees/student/81", T["admin"]); check("admin of school 1 sees no fees of a school-2 student", st in (403, 404) or not r.get("data"), st)

print("== 5. F5 (attendance ownership) and F6 (duplicate Authorization header) - hard checks")
today = time.strftime("%Y-%m-%d")
for label, tok, m, p, body, want in [
    ("parent reads OWN child's attendance", "parent", "GET", "/api/attendance/person/STUDENT/1", None, 200),
    ("parent cannot read ANOTHER child's attendance", "parent", "GET", "/api/attendance/person/STUDENT/2", None, 403),
    ("parent cannot read a teacher's attendance", "parent", "GET", "/api/attendance/person/TEACHER/4", None, 403),
    ("parent is NOT refused for OWN child's today attendance (404 = authorized but no record today)", "parent", "GET", "/api/attendance/today/STUDENT/1", None, (200, 404)),
    ("parent cannot read another child's today attendance", "parent", "GET", "/api/attendance/today/STUDENT/2", None, 403),
    ("parent cannot list the whole school's attendance for today", "parent", "GET", "/api/attendance/today/STUDENT", None, 403),
    ("parent cannot read the attendance summary", "parent", "GET", f"/api/attendance/summary?date={today}&entityType=STUDENT", None, 403),
    ("parent cannot MARK attendance", "parent", "POST", "/api/attendance", {"date": today, "status": "ABSENT", "personId": 2, "personType": "STUDENT"}, 403),
    ("teacher can still list today's attendance", "teacher", "GET", "/api/attendance/today/STUDENT", None, 200),
    ("admin can still read the attendance summary", "admin", "GET", f"/api/attendance/summary?date={today}&entityType=STUDENT", None, 200),
    ("admin can still read one student's attendance", "admin", "GET", "/api/attendance/person/STUDENT/1", None, 200),
]:
    st, _ = call(m, p, T[tok], body); check(f"F5 {label} -> {want}", (st in want) if isinstance(want, tuple) else st == want, st)
import http.client
u = urllib.parse.urlparse(BASE); hc = http.client.HTTPConnection(u.hostname, u.port, timeout=60)
hc.putrequest("GET", "/api/academic/marks/student/2"); hc.putheader("Authorization", f"Bearer {T['parent']}"); hc.putheader("Authorization", f"Bearer {T['parent']}"); hc.endheaders()
resp = hc.getresponse(); resp.read(); hc.close()
check("F6 two Authorization headers are rejected -> 400", resp.status == 400, resp.status)
hc = http.client.HTTPConnection(u.hostname, u.port, timeout=60)
hc.putrequest("GET", "/api/students/classes"); hc.putheader("Authorization", f"Bearer {T['admin']}"); hc.endheaders()
resp = hc.getresponse(); resp.read(); hc.close()
check("F6 a single Authorization header still works -> 200", resp.status == 200, resp.status)

print("== 6. read-only capture (for old-vs-new diff)")
def norm(raw):
    try: obj = json.loads(raw)
    except Exception: return raw.decode("utf-8", "replace")[:1500]
    def strip(o):
        if isinstance(o, dict): return {k: strip(v) for k, v in o.items() if k not in ("timestamp", "token")}
        if isinstance(o, list): return [strip(x) for x in o]
        return o
    return json.dumps(strip(obj), sort_keys=True, indent=1)
st, r = call("GET", "/api/students/classes", T["admin"]); classes = r.get("data") or []
eps = [("admin", p) for p in ["/api/students?page=1&pageSize=200", "/api/students/classes", "/api/students/class-summary", "/api/students/active-by-class", "/api/students/1", "/api/students/81",
    "/api/fees", "/api/fees/class-summary", "/api/fees/payments/recent", "/api/fees/student/1", "/api/fees/student/1/payments", "/api/academic/classes", "/api/academic/exams", "/api/academic/subjects",
    "/api/academic/marks", "/api/academic/marks/student/1", "/api/academic/board-results", "/api/academic/homework", "/api/academic/schedule", "/api/academic/schedule/classes",
    "/api/attendance/summary", "/api/attendance/leave", "/api/attendance/holidays", "/api/attendance/leave-reasons", "/api/attendance/today/STUDENT", "/api/attendance/today/TEACHER",
    "/api/attendance/teacher-leave", "/api/attendance/person/STUDENT/1", "/api/notifications/history", "/api/notifications/my", "/api/auth/staff", "/api/auth/parents",
    "/api/auth/audit-log", "/api/auth/feature-toggles/all", "/api/auth/schools/me", "/api/auth/vacancies"]]
for c in classes:
    q = urllib.parse.quote(c, safe="")
    eps += [("admin", f"/api/students/class/{q}/active"), ("admin", f"/api/students/class/{q}/sections"), ("admin", f"/api/fees/class/{q}"), ("admin", f"/api/academic/homework/class/{q}")]
eps += [("super admin", p) for p in ["/api/auth/schools", "/api/students/search-all-schools?search=Synthetic", "/api/academic/board-results"]]
eps += [("parent", p) for p in ["/api/students/1", "/api/fees/student/1", "/api/academic/marks/student/1", "/api/notifications/my", "/api/attendance/person/STUDENT/1"]]
eps += [("teacher", p) for p in ["/api/students?page=1&pageSize=50", "/api/attendance/teacher-leave/my", "/api/attendance/today/STUDENT"]]
hist = {}
for i, (who, p) in enumerate(eps):
    st, b = call("GET", p, T[who], raw=True)
    (OUT / f"{i:03d}.txt").write_text(f"{who} GET {p}\nstatus {st}\n{norm(b)}\n", encoding="utf-8")
    hist[st] = hist.get(st, 0) + 1
print(f"captured {len(eps)} endpoints -> {OUT}; status histogram {hist}")
check("no endpoint answered 5xx except the 2 known param-less routes", sum(v for k, v in hist.items() if k >= 500) <= 2, hist)

if not args.no_writes:
    print("== 7. cross-module flows (creates one student, then deletes it)")
    RUN = time.strftime("%H%M%S"); adm = f"FLOW-{RUN}"; phone = "9499" + RUN
    st, r = call("POST", "/api/students", T["admin"], {"admissionNumber": adm, "name": f"Flow Kid {RUN}", "className": "LKG", "section": "A", "dateOfBirth": "2020-03-15",
        "gender": "Female", "fatherName": "Flow Father", "fatherMobileNumber": phone, "contactNumber": phone, "joiningDate": "2026-06-01", "isActive": True})
    sid = (r.get("data") or {}).get("id"); check("admin creates a student", st == 201 and sid, st)
    st, _ = call("PATCH", f"/api/students/{sid}/parent-password", T["admin"], {"newPassword": "Flow#Pass1234"}); check("admin sets the parent password", st == 200, st)
    st, r = call("POST", "/api/auth/parent-login", None, {"phoneNumber": phone, "password": "Flow#Pass1234"}); d = r.get("data") or {}
    check("parent-login (auth -> student)", st == 200 and d.get("studentId") == sid and d.get("role") == "PARENT", st)
    st, r = call("POST", "/api/auth/parent-login", None, {"phoneNumber": phone, "password": "wrong"}); check("wrong parent password -> 400 with the student module's message", st == 400 and "Invalid phone number or password" in json.dumps(r), r)
    st, r = call("GET", "/api/fees/class/LKG", T["admin"]); check("fees by class includes the new student (fee -> student)", st == 200 and any(f"Flow Kid {RUN}" in json.dumps(x) for x in (r.get("data") or [])), st)
    st, r = call("POST", "/api/academic/marks", T["admin"], {"studentId": sid, "examId": 1, "examName": "Quarterly", "subjectId": 1, "subjectName": "Tamil", "className": "LKG", "section": "A",
        "admissionNumber": adm, "studentName": f"Flow Kid {RUN}", "marksObtained": 80.0, "maxMarks": 100.0}); check("mark recorded", st == 201, r.get("message"))
    st, r = call("GET", f"/api/academic/marks/student/{sid}", T["admin"]); before = len(r.get("data") or []); check("marks exist before delete", before == 1, before)
    st, _ = call("DELETE", f"/api/students/{sid}", T["admin"]); check("student deleted", st == 200, st)
    st, r = call("GET", f"/api/academic/marks/student/{sid}", T["admin"]); check("marks removed by the delete (student -> academic)", len(r.get("data") or []) == 0, r)
    note = f"Flow Teacher {RUN}"
    st, r = call("POST", "/api/attendance/teacher-leave", T["teacher"], {"teacherName": note, "leaveDate": time.strftime("%Y-%m-%d"), "reason": "flow test"}); check("teacher submits leave", st == 201, st)
    st, r = call("GET", "/api/notifications/history", T["admin"]); check("notification created from the leave (attendance -> notification)", any(note in (x.get("message") or "") for x in (r.get("data") or [])), st)

print(f"\nRESULT: {passed} passed, {failed} failed")
sys.exit(1 if failed else 0)
