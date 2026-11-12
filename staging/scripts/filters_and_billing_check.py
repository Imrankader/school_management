"""Checks for the two reported admin-portal bugs, over HTTP with real logins (synthetic data only: it records payments).
  python staging/scripts/filters_and_billing_check.py http://localhost:8090 --credentials staging/credentials.txt

1. Student filters: status/section must be applied by the server across ALL pages (expected results are computed
   independently from the unfiltered list).
2. Double submit: 4 simultaneous identical payments must record exactly ONE payment; a different payment must still work.
Exit 0 only if everything passes."""
import argparse, concurrent.futures, json, pathlib, re, sys, time, urllib.error, urllib.request

ap = argparse.ArgumentParser(); ap.add_argument("base"); ap.add_argument("--credentials", required=True)
args = ap.parse_args(); BASE = args.base.rstrip("/")
if not re.match(r"http://(localhost|127\.0\.0\.1)", BASE): sys.exit("REFUSING: local URL only (this writes payments)")
who = pw = None
for l in pathlib.Path(args.credentials).read_text(encoding="utf-8").splitlines():
    if l.startswith("admin (school 1)"): _, who, pw = [x.strip() for x in l.split("|")]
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
        with urllib.request.urlopen(req, timeout=120) as r: b, st = r.read(), r.status
    except urllib.error.HTTPError as e: b, st = e.read(), e.code
    try: return st, json.loads(b)
    except Exception: return st, {}
st, r = call("POST", "/api/auth/login", body={"email": who, "password": pw}); TOK = r["data"]["token"]

print("== 1. student filters are applied by the server, across all pages")
# The seed gives every class a single section, which would make the section checks vacuous: add students with other sections
# (mixed case) and one inactive, in class LKG, so classes really mix sections and statuses.
RUN = time.strftime("%H%M%S")
for i, (sec, active) in enumerate([("B", True), ("B", False), ("b", True), ("C", True), ("B", False)]):
    st, r = call("POST", "/api/students", TOK, {"admissionNumber": f"FLT-{RUN}-{i}", "name": f"Filter Check {RUN} {i}", "className": "LKG", "section": sec,
        "dateOfBirth": "2020-03-15", "gender": "Female", "fatherName": "F", "fatherMobileNumber": f"9488{RUN}{i}", "contactNumber": f"9488{RUN}{i}",
        "joiningDate": "2026-06-01", "isActive": True})
    sid = (r.get("data") or {}).get("id")
    if sid and not active: call("PATCH", f"/api/students/{sid}/status", TOK, {"status": "INACTIVE"})
def fetch(params):
    out, page = [], 1
    while True:
        q = "&".join(f"{k}={v}" for k, v in {**params, "page": page, "pageSize": 200}.items())
        st, r = call("GET", "/api/students?" + q, TOK); d = r["data"]; out += d["data"]
        if page >= d["pagination"]["totalPages"]: return out, d["pagination"]
        page += 1
st, r = call("GET", "/api/students/classes", TOK); classes = r["data"]
everything = {c: fetch({"className": c.replace(" ", "%20")})[0] for c in classes}
nontrivial = 0
for c, rows in everything.items():
    cq = c.replace(" ", "%20")
    for status in ("Active", "Inactive"):
        want = [s["id"] for s in rows if (s.get("isActive") is not False) == (status == "Active")]
        # ask for a SMALL page so the answer only comes out right if filtering happens before paging
        got_ids, pag = [], None
        page = 1
        while True:
            stt, rr = call("GET", f"/api/students?className={cq}&status={status}&page={page}&pageSize=3", TOK); d = rr["data"]
            got_ids += [s["id"] for s in d["data"]]; pag = d["pagination"]
            if page >= pag["totalPages"]: break
            page += 1
        ok = sorted(got_ids) == sorted(want) and pag["total"] == len(want)
        check(f"{c}: status={status} -> {len(want)} students across pages (server total {pag['total']})", ok, f"got {len(got_ids)}")
        nontrivial += len(want) > 0
    for sec in sorted({(s.get("section") or "").strip() for s in rows if (s.get("section") or "").strip()}):
        want = [s["id"] for s in rows if (s.get("section") or "").strip().lower() == sec.lower()]
        got, pag = fetch({"className": cq, "section": sec})
        check(f"{c}: section={sec} -> {len(want)} students", sorted(s["id"] for s in got) == sorted(want) and pag["total"] == len(want), f"got {len(got)}")
    want = [s["id"] for s in rows if (s.get("isActive") is False) and (s.get("section") or "").strip().lower() == "a"]
    got, pag = fetch({"className": cq, "status": "Inactive", "section": "a"})
    check(f"{c}: status=Inactive AND section=a (case-insensitive) -> {len(want)}", sorted(s["id"] for s in got) == sorted(want), f"got {len(got)}")
check("the filters were exercised on real (non-empty) result sets", nontrivial >= 3, nontrivial)

print("== 2. double submit: 4 simultaneous identical payments record exactly ONE")
st, r = call("GET", "/api/fees/student/2", TOK); fee = (r["data"] or [None])[0]
fee_id, pending = fee["id"], float(fee["pendingAmount"])
check("found a bill with an outstanding balance to pay against", pending > 100, pending)
body = {"amountPaid": 111, "paymentDate": time.strftime("%Y-%m-%d"), "paymentMethod": "ONLINE", "note": "double submit check"}
st, before = call("GET", f"/api/fees/{fee_id}/payments", TOK); n_before = len(before["data"])
with concurrent.futures.ThreadPoolExecutor(max_workers=4) as ex:
    results = list(ex.map(lambda _: call("POST", f"/api/fees/{fee_id}/payments", TOK, body), range(4)))
codes = sorted(s for s, _ in results)
st, after = call("GET", f"/api/fees/{fee_id}/payments", TOK); recorded = len(after["data"]) - n_before
check(f"exactly one of the 4 identical requests is accepted (statuses {codes})", sum(1 for s in codes if s in (200, 201)) == 1, codes)
check("the other 3 are refused with the 'already recorded' message", sum(1 for s, r in results if s == 400 and "already recorded" in json.dumps(r)) == 3, codes)
check(f"the payment history gained exactly 1 row (gained {recorded})", recorded == 1, recorded)
st, r = call("GET", "/api/fees/student/2", TOK); paid_after = float(r["data"][0]["paidAmount"])
check("the bill's paid amount rose by the amount ONCE (111)", abs(paid_after - float(fee["paidAmount"]) - 111) < 0.01, paid_after)
st, r = call("POST", f"/api/fees/{fee_id}/payments", TOK, {**body, "amountPaid": 222})
check("a different payment (different amount) is still accepted", st in (200, 201), st)
print(f"\nRESULT: {passed} passed, {failed} failed"); sys.exit(1 if failed else 0)
