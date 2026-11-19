"""Staging check for "Super Admin chooses which school sees a Board Result" (LOCAL staging only, synthetic data).

  python staging/scripts/board_results_targeting_check.py run            http://localhost:7861 --credentials staging/credentials.txt
  docker restart school-staging-app-new-1   (wait for /actuator/health = UP)
  python staging/scripts/board_results_targeting_check.py after-restart  http://localhost:7861 --credentials staging/credentials.txt

run            creates three results (all schools / school A / school B), checks who sees what, moves one with
               Super Admin's edit, checks a school Admin cannot reach another school's result, then deletes the
               two school-specific ones and LEAVES "ZZ-TEST All" so the restart can be checked.
after-restart  checks "ZZ-TEST All" still has no school after the boot backfill, then deletes every ZZ-TEST row.
Logins come from the credentials file and are never printed. Refuses non-local URLs."""
import argparse, json, pathlib, re, sys, urllib.error, urllib.request

ap = argparse.ArgumentParser()
ap.add_argument("phase", choices=["run", "after-restart"])
ap.add_argument("base")
ap.add_argument("--credentials", required=True)
args = ap.parse_args()
BASE = args.base.rstrip("/")
if not re.match(r"http://(localhost|127\.0\.0\.1)", BASE):
    sys.exit("REFUSING: not a local URL")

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

def call(method, path, token=None, body=None):
    h = {"Content-Type": "application/json"}
    if token:
        h["Authorization"] = "Bearer " + token
    req = urllib.request.Request(BASE + path, method=method, headers=h, data=json.dumps(body).encode() if body is not None else None)
    try:
        with urllib.request.urlopen(req, timeout=90) as r:
            b, st = r.read(), r.status
    except urllib.error.HTTPError as e:
        b, st = e.read(), e.code
    try:
        return st, json.loads(b)
    except Exception:
        return st, {}

def login(kind):
    who, pw = creds[kind]
    if who.isdigit():
        st, r = call("POST", "/api/auth/parent-login", body={"phoneNumber": who, "password": pw})
    else:
        st, r = call("POST", "/api/auth/login", body={"email": who, "password": pw})
    tok = (r.get("data") or {}).get("token") or r.get("token")
    if st != 200 or not tok:
        sys.exit(f"login failed for {kind}: HTTP {st}")
    return tok

def results(tok):
    st, r = call("GET", "/api/academic/board-results", tok)
    return {x["studentName"]: x for x in (r.get("data") or []) if str(x.get("studentName", "")).startswith("ZZ-TEST")}

def payload(name, school_id):
    return {"studentName": name, "board": "CBSE", "standard": "X", "academicYear": "2026-2027",
            "subjects": [{"subjectName": "Maths", "marks": 90}], "schoolId": school_id}

SUPER = login("super admin")

def delete_all_test_rows():
    for x in results(SUPER).values():
        call("DELETE", f"/api/academic/board-results/{x['id']}", SUPER)

if args.phase == "after-restart":
    rows = results(SUPER)
    check("'ZZ-TEST All' survived the restart", "ZZ-TEST All" in rows)
    check("'ZZ-TEST All' still has no school (not moved to Default School by the boot backfill)",
          "ZZ-TEST All" in rows and rows["ZZ-TEST All"].get("schoolId") is None, str(rows.get("ZZ-TEST All", {}).get("schoolId")))
    delete_all_test_rows()
    check("every ZZ-TEST row cleaned up", not results(SUPER))
    print(f"\n{passed} passed, {failed} failed")
    sys.exit(1 if failed else 0)

ADMIN1, PARENT1, PARENT2 = login("admin"), login("parent"), login("parent2")
st, r = call("GET", "/api/auth/schools", SUPER)
ids = sorted(s["id"] for s in (r.get("data") or []))
if len(ids) < 2:
    sys.exit("need at least two schools in staging")
S1, S2 = ids[0], ids[1]
delete_all_test_rows()  # start clean if an earlier run was interrupted

try:
    made = {}
    for name, sid in (("ZZ-TEST All", None), ("ZZ-TEST S1", S1), ("ZZ-TEST S2", S2)):
        path = "/api/academic/board-results" + (f"?schoolId={sid}" if sid else "")
        st, r = call("POST", path, SUPER, payload(name, sid))
        made[name] = (r.get("data") or {}).get("id")
        check(f"Super Admin creates {name}", st == 201 and made[name], f"HTTP {st}")

    sa = results(SUPER)
    check("Super Admin sees all three", {"ZZ-TEST All", "ZZ-TEST S1", "ZZ-TEST S2"} <= set(sa))
    check("school id is stored: All=None, S1=school A, S2=school B",
          sa["ZZ-TEST All"]["schoolId"] is None and sa["ZZ-TEST S1"]["schoolId"] == S1 and sa["ZZ-TEST S2"]["schoolId"] == S2)

    a1, p1, p2 = set(results(ADMIN1)), set(results(PARENT1)), set(results(PARENT2))
    check("Admin of school A sees All + S1, not S2", a1 == {"ZZ-TEST All", "ZZ-TEST S1"}, str(sorted(a1)))
    check("Parent of school A sees All + S1, not S2", p1 == {"ZZ-TEST All", "ZZ-TEST S1"}, str(sorted(p1)))
    check("Parent of school B sees All + S2, not S1", p2 == {"ZZ-TEST All", "ZZ-TEST S2"}, str(sorted(p2)))

    st, r = call("PUT", f"/api/academic/board-results/{made['ZZ-TEST S1']}", SUPER, payload("ZZ-TEST S1", S2))
    check("Super Admin moves S1 to school B", st == 200 and (r.get("data") or {}).get("schoolId") == S2, f"HTTP {st}")
    p1, p2 = set(results(PARENT1)), set(results(PARENT2))
    check("after the move: school B parent sees S1, school A parent no longer does",
          "ZZ-TEST S1" in p2 and "ZZ-TEST S1" not in p1)

    st, r = call("PUT", f"/api/academic/board-results/{made['ZZ-TEST S1']}", SUPER, payload("ZZ-TEST S1", None))
    check("Super Admin sets S1 to All schools", st == 200 and (r.get("data") or {}).get("schoolId") is None, f"HTTP {st}")
    p1, p2 = set(results(PARENT1)), set(results(PARENT2))
    check("All-schools S1 is visible to both parents", "ZZ-TEST S1" in p1 and "ZZ-TEST S1" in p2)

    st, r = call("PUT", f"/api/academic/board-results/{made['ZZ-TEST S2']}", ADMIN1, payload("ZZ-TEST S2", S1))
    check("school A Admin cannot edit school B's result", st != 200, f"HTTP {st}")
    check("...and it stays with school B", results(SUPER)["ZZ-TEST S2"]["schoolId"] == S2)
finally:
    for name in ("ZZ-TEST S1", "ZZ-TEST S2"):
        x = results(SUPER).get(name)
        if x:
            call("DELETE", f"/api/academic/board-results/{x['id']}", SUPER)
    check("school-specific test rows cleaned up (ZZ-TEST All left for the restart check)", set(results(SUPER)) <= {"ZZ-TEST All"})

print(f"\n{passed} passed, {failed} failed")
sys.exit(1 if failed else 0)
