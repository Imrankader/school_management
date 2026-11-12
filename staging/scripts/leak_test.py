"""Leak test for the masking scripts (LOCAL clones only).
  leak_test.py collect <db-suffix> <outdir>   BEFORE masking: ORIGINAL values of every masked (M) column, minus
                                              values that legitimately appear in kept (S) columns, minus our own outputs
  leak_test.py check   <db-suffix> <outdir>   AFTER masking: fail if any of those original values is still present in
                                              ANY text column of ANY table (even a column we never meant to touch)
Originals are written to <outdir> (a throw-away temp dir) and must be deleted by the caller."""
import pathlib, re, subprocess, sys

MODS = ["auth", "student", "academic", "attendance", "fee", "notification"]
SQLDIR = pathlib.Path(__file__).resolve().parent.parent / "sql"
OUR_OUTPUTS = re.compile(
    r"^(Staff|masked|Area|600000|Staging School|Leave reason \(masked\)|Vacancy description \(masked\)|"
    r"Homework description \(masked\)|Fee description \(masked\)|"
    r"((Student|Parent|Admin|Teacher|Super Admin|User|Address|Father of Student|Mother of Student|Guardian of Student|"
    r"Board Student|Staging School|Vacancy|Homework|Notification) [0-9]+)|ADM[0-9]{5}|BRADM[0-9]{5}|"
    r"user[0-9]+@staging\.invalid|unknown[0-9]+@staging\.invalid|9[0-5]000[0-9]{5})$")


def psql(db, sql, stdin=None):
    p = subprocess.run(["docker", "exec", "-i", "school-postgres", "psql", "-U", "postgres", "-d", db, "-v", "ON_ERROR_STOP=1", "-Atq", "-c", sql],
                       input=stdin, capture_output=True, text=True, encoding="utf-8")
    if p.returncode != 0:
        raise SystemExit(f"psql failed on {db}: {p.stderr.strip()[:300]}")
    return p.stdout


def classes(module, cls):
    txt = (SQLDIR / f"mask_{module}.sql").read_text(encoding="utf-8")
    return re.findall(r"\('([a-z_]+)', '([a-z_]+)', '%s'\)" % cls, txt)


def values_sql(cols):
    return " union ".join(f'select distinct "{c}"::text v from "{t}" where "{c}" is not null and length("{c}"::text) >= 5' for t, c in cols)


def esc(v):  # COPY text format
    return v.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r")


def collect(suffix, outdir):
    total = 0
    for m in MODS:
        db = f"sms_{m}_{suffix}"
        mq, sq = values_sql(classes(m, "M")), values_sql(classes(m, "S"))
        sql = f"({mq})" + (f" except ({sq})" if sq else "")
        vals = [v for v in psql(db, sql).split("\n") if v and not OUR_OUTPUTS.match(v)]
        (pathlib.Path(outdir) / f"{m}.txt").write_text("\n".join(vals), encoding="utf-8")
        total += len(vals)
    print(f"collected {total} distinct original values")


def check(suffix, outdir):
    bad_total = 0
    for m in MODS:
        db = f"sms_{m}_{suffix}"
        vals = [v for v in (pathlib.Path(outdir) / f"{m}.txt").read_text(encoding="utf-8").split("\n") if v]
        body = "create temp table o(v text);\ncopy o from stdin;\n" + "\n".join(esc(v) for v in vals) + "\n\\.\n"
        body += r"""do $$ declare r record; n bigint; tot bigint := 0; begin
  for r in select table_name t, column_name c from information_schema.columns where table_schema='public' and data_type in ('character varying','text','character') loop
    execute format('select count(*) from public.%I where %I in (select v from o)', r.t, r.c) into n;
    if n > 0 then tot := tot + n; raise warning 'LEAK %.% : % rows', r.t, r.c, n; end if;
  end loop; perform set_config('mask.leaks', tot::text, false); end $$;
select current_setting('mask.leaks');
"""
        p = subprocess.run(["docker", "exec", "-i", "school-postgres", "psql", "-U", "postgres", "-d", db, "-v", "ON_ERROR_STOP=1", "-Atq"],
                           input=body, capture_output=True, text=True, encoding="utf-8")
        n = int((p.stdout.strip().split("\n") or ["-1"])[-1] or -1)
        for line in p.stderr.splitlines():
            if "LEAK" in line:
                print("   ", line.strip())
        print(("PASS" if n == 0 else "FAIL") + f" leak test sms_{m}: {len(vals)} original values checked, {n} survivors")
        bad_total += max(n, 0) + (1 if n < 0 else 0)
    sys.exit(1 if bad_total else 0)


if __name__ == "__main__":
    {"collect": collect, "check": check}[sys.argv[1]](sys.argv[2], sys.argv[3])
