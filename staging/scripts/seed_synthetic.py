"""Seeds the six EMPTY (schema-only) databases with deterministic synthetic data and creates the staging accounts.

  python staging/scripts/seed_synthetic.py --local <suffix>          databases sms_<module>_<suffix> in the local container
  python staging/scripts/seed_synthetic.py --env-file staging/.env.staging   the six *_DB_URL of a STAGING env file
                                                                      (runs guard.sh first; refuses on any failure)
Account passwords are random, written ONLY to the credentials file (default staging/credentials.txt, git-ignored)
and never printed. Only bcrypt hashes are passed to the databases. Every seed refuses a non-empty database."""
import argparse, os, pathlib, re, secrets, string, subprocess, sys, time

HERE = pathlib.Path(__file__).resolve().parent
SQLDIR = HERE.parent / "sql" / "synthetic"
MODS = ["auth", "student", "academic", "attendance", "fee", "notification"]
SETVAL = r"""
DO $sv$ DECLARE r record; BEGIN
  FOR r IN SELECT table_name AS t FROM information_schema.columns WHERE table_schema = 'public' AND column_name = 'id' LOOP
    EXECUTE format($f$SELECT setval(pg_get_serial_sequence('public.%I', 'id'), GREATEST((SELECT COALESCE(max(id), 0) FROM public.%I), 1), (SELECT max(id) IS NOT NULL FROM public.%I))$f$, r.t, r.t, r.t);
  END LOOP;
END $sv$;
"""


def make_password():
    pools = [string.ascii_lowercase, string.ascii_uppercase, string.digits, "!#%+-="]
    chars = [secrets.choice(p) for p in pools] + [secrets.choice("".join(pools)) for _ in range(14)]
    secrets.SystemRandom().shuffle(chars)
    return "".join(chars)


def bcrypt_hash(plain):
    """Hash with pgcrypto in a throw-away LOCAL database ($2a$ is what Spring's BCryptPasswordEncoder accepts)."""
    def run(db, sql, **kw):
        return subprocess.run(["docker", "exec", "-i", "school-postgres", "psql", "-U", "postgres", "-d", db, "-v", "ON_ERROR_STOP=1", "-Atq"],
                              input=sql, capture_output=True, text=True, **kw)
    run("postgres", "drop database if exists sms_hash_tmp; create database sms_hash_tmp;")
    r = run("sms_hash_tmp", "create extension pgcrypto;\nselect crypt($pw$%s$pw$, gen_salt('bf', 10));" % plain)
    run("postgres", "drop database sms_hash_tmp;")
    h = (r.stdout.strip().splitlines() or [""])[-1]
    if not re.fullmatch(r"\$2a\$10\$[./A-Za-z0-9]{53}", h):
        raise SystemExit("could not create a bcrypt hash (is the local container school-postgres running?)")
    return h


def read_env(path):
    env = {}
    for line in pathlib.Path(path).read_text(encoding="utf-8").splitlines():
        if line and not line.startswith("#") and "=" in line:
            k, v = line.split("=", 1)
            env[k.strip()] = v.strip()
    return env


RESET = r"""
DO $rs$ DECLARE t text; BEGIN
  SELECT string_agg(format('%I.%I', schemaname, tablename), ', ') INTO t FROM pg_tables WHERE schemaname = 'public';
  IF t IS NOT NULL THEN EXECUTE 'TRUNCATE ' || t || ' RESTART IDENTITY CASCADE'; END IF;
END $rs$;
"""


def build_script(module, vars_, reset=False):
    prelude = (SQLDIR / "_prelude.sql").read_text(encoding="utf-8")
    body = (SQLDIR / f"seed_{module}.sql").read_text(encoding="utf-8")
    return "\\set ON_ERROR_STOP on\nBEGIN;\n" + (RESET if reset else "") + prelude + "\n" + body + "\n" + SETVAL + "\nCOMMIT;\nSELECT 'SEED_OK " + module + "';\n"


def psql_cmd(args, module, vars_):
    v = []
    for k, val in vars_.items():
        v += ["-v", f"{k}={val}"]
    if args.local:
        return ["docker", "exec", "-i", "school-postgres", "psql", "-U", "postgres", "-d", f"sms_{module}_{args.local}", "-v", "ON_ERROR_STOP=1", "-Atq"] + v, None
    env = read_env(args.env_file)
    m = re.fullmatch(r"jdbc:postgresql://([^/:?]+)(?::(\d+))?/([^?]+)(?:\?.*)?", env[f"{module.upper()}_DB_URL"])
    host, port, db = m.group(1), m.group(2) or "5432", m.group(3)
    conn = f"host={host} port={port} dbname={db} user={env['DB_USERNAME']} sslmode=require"
    penv = dict(os.environ, PGPASSWORD=env["DB_PASSWORD"])
    return ["docker", "run", "--rm", "-i", "-e", "PGPASSWORD", "postgres:18-alpine", "psql", conn, "-v", "ON_ERROR_STOP=1", "-Atq"] + v, penv


def main():
    ap = argparse.ArgumentParser()
    g = ap.add_mutually_exclusive_group(required=True)
    g.add_argument("--local")
    g.add_argument("--env-file")
    ap.add_argument("--credentials", default=str(HERE.parent / "credentials.txt"))
    ap.add_argument("--reset", action="store_true", help="TRUNCATE every table of the six STAGING databases first (guard-checked); needed to re-seed")
    args = ap.parse_args()

    if args.env_file:
        # Git Bash cannot open absolute Windows paths containing spaces: run from the repo root with relative paths
        root = HERE.parent.parent
        rel_env = pathlib.Path(os.path.relpath(pathlib.Path(args.env_file).resolve(), root)).as_posix()
        r = subprocess.run(["bash", "staging/scripts/guard.sh", rel_env], capture_output=True, text=True, cwd=root)
        print(r.stdout.strip().splitlines()[-1] if r.stdout.strip() else "guard produced no output: " + r.stderr.strip()[:200])
        if r.returncode != 0:
            sys.exit("REFUSING to seed: guard.sh did not pass")

    pw = {k: make_password() for k in ("superadmin", "admin", "teacher", "parent")}
    vars_ = {f"{k}_hash": bcrypt_hash(v) for k, v in pw.items()}
    vars_["unusable_hash"] = bcrypt_hash(make_password())          # nobody knows this password

    cred = pathlib.Path(args.credentials)
    cred.write_text(
        "# Synthetic staging accounts. Generated %s. Git-ignored - do NOT commit or paste into chat.\n"
        "# role | login | password\n"
        "super admin | staging.superadmin@staging.invalid | %s\n"
        "admin (school 1) | staging.admin1@staging.invalid | %s\n"
        "teacher (school 1, class LKG/A) | staging.teacher1@staging.invalid | %s\n"
        "parent (school 1, Synthetic Student 001) | phone 9400000001 | %s\n"
        "parent (school 2, Synthetic Student 081) | phone 9400000081 | %s\n"
        % (time.strftime("%Y-%m-%d %H:%M"), pw["superadmin"], pw["admin"], pw["teacher"], pw["parent"], pw["parent"]),
        encoding="utf-8")
    try:
        os.chmod(cred, 0o600)
    except OSError:
        pass
    for m in MODS:
        cmd, penv = psql_cmd(args, m, vars_)
        p = subprocess.run(cmd, input=build_script(m, vars_, args.reset), capture_output=True, text=True, env=penv, encoding="utf-8")
        ok = f"SEED_OK {m}" in p.stdout
        err = [l for l in p.stderr.splitlines() if "ERROR" in l or "FATAL" in l]
        print(("OK   " if ok else "FAIL ") + m + ("" if ok else "  " + (err[0][:200] if err else p.stderr.strip()[:200])))
        if not ok:
            sys.exit(f"seeding stopped at {m}; earlier modules stay seeded, the failed one rolled back")

    print(f"credentials written to {cred} (not printed)")


if __name__ == "__main__":
    main()
