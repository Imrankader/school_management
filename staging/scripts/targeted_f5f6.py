"""Targeted post-fix verification (not the full regression): real logins for admin / teacher / parent, then the F5 and F6 checks.
  python staging/scripts/targeted_f5f6.py http://localhost:7861 --credentials staging/credentials.txt
Only reads, plus ONE attempted write by a parent that must be rejected (403, nothing written). Exit 0 only if every check passes."""
import argparse, http.client, json, pathlib, re, sys, time, urllib.error, urllib.parse, urllib.request

ap = argparse.ArgumentParser(); ap.add_argument("base"); ap.add_argument("--credentials", required=True)
args = ap.parse_args(); BASE = args.base.rstrip("/")
if not re.match(r"http://(localhost|127\.0\.0\.1)", BASE): sys.exit("REFUSING: local URL only")
cred = {}
for l in pathlib.Path(args.credentials).read_text(encoding="utf-8").splitlines():
    if "|" in l and not l.startswith("#"):
        r, who, pw = [x.strip() for x in l.split("|")]; cred[r.split(" (")[0] + ("2" if "school 2" in r else "")] = (who.replace("phone ", ""), pw)
passed = failed = 0
def check(label, ok, detail=""):
    global passed, failed
    passed, failed = (passed + 1, failed) if ok else (passed, failed + 1)
    print(("PASS " if ok else "FAIL ") + label + (f"   [{detail}]" if not ok and detail != "" else ""))
def call(m, p, tok=None, body=None):
    h = {"Content-Type": "application/json"}
    if tok: h["Authorization"] = "Bearer " + tok
    req = urllib.request.Request(BASE + p, method=m, headers=h, data=json.dumps(body).encode() if body is not None else None)
    try:
        with urllib.request.urlopen(req, timeout=90) as r: b, st = r.read(), r.status
    except urllib.error.HTTPError as e: b, st = e.read(), e.code
    try: return st, json.loads(b)
    except Exception: return st, {}
def raw(headers):
    u = urllib.parse.urlparse(BASE); c = http.client.HTTPConnection(u.hostname, u.port, timeout=60)
    c.putrequest("GET", "/api/students/classes")
    for v in headers: c.putheader("Authorization", v)
    c.endheaders(); r = c.getresponse(); r.read(); c.close(); return r.status

T = {}
for kind in ("admin", "teacher", "parent"):
    who, pw = cred[kind]
    st, r = call("POST", "/api/auth/parent-login" if who.isdigit() else "/api/auth/login",
                 body={"phoneNumber": who, "password": pw} if who.isdigit() else {"email": who, "password": pw})
    T[kind] = (r.get("data") or {}).get("token"); check(f"real login: {kind}", st == 200 and bool(T[kind]), st)
if not all(T.values()): sys.exit("login failed - stopping")
today = time.strftime("%Y-%m-%d")
for label, tok, m, p, body, want in [
    ("parent reads OWN child's attendance", "parent", "GET", "/api/attendance/person/STUDENT/1", None, 200),
    ("parent CANNOT read another student's attendance", "parent", "GET", "/api/attendance/person/STUDENT/2", None, 403),
    ("parent CANNOT read another student's today attendance", "parent", "GET", "/api/attendance/today/STUDENT/2", None, 403),
    ("parent CANNOT list the school's attendance", "parent", "GET", "/api/attendance/today/STUDENT", None, 403),
    ("parent CANNOT mark attendance (nothing is written)", "parent", "POST", "/api/attendance", {"date": today, "status": "ABSENT", "personId": 2, "personType": "STUDENT"}, 403),
    ("teacher can still list attendance", "teacher", "GET", "/api/attendance/today/STUDENT", None, 200),
    ("teacher can still read a student's attendance", "teacher", "GET", "/api/attendance/person/STUDENT/2", None, 200),
    ("admin can still read the summary", "admin", "GET", f"/api/attendance/summary?date={today}&entityType=STUDENT", None, 200),
    ("admin can still read a student's attendance", "admin", "GET", "/api/attendance/person/STUDENT/2", None, 200)]:
    st, _ = call(m, p, T[tok][0] if isinstance(T[tok], tuple) else T[tok], body); check(f"F5 {label} -> {want}", st == want, st)
check("F6 two Authorization headers -> 400", raw([f"Bearer {T['admin']}", f"Bearer {T['admin']}"]) == 400)
check("F6 one Authorization header -> 200", raw([f"Bearer {T['admin']}"]) == 200)
print(f"\nRESULT: {passed} passed, {failed} failed"); sys.exit(1 if failed else 0)
