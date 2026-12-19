# Staging runbook - Option S (schema-only branch + synthetic data)

Decision: **schema-only + synthetic** (chosen after `docs/modular-monolith-staging-security-review.md`).
No production row is ever copied. The synthetic seed and regression were already proven locally (see "Local proof").
Steps marked **YOU** are Neon-console actions; steps marked **ME** I run only after you tell me the previous step is done.
Nothing here touches the `production` branch or its data.

## Branches

```
production      (live; protected; never connected to by anything below)
  '-- staging-base   SCHEMA-ONLY root branch, then seeded with synthetic data (no application connects to it)
        |-- staging-old   child, for the current production image (school-railway:9cbfa58)
        '-- staging-new   child, for the modular monolith (school-monolith:staging)
```
Reset either child to the seeded state any time: Console -> branch -> Reset from parent.

## Steps

1. **YOU - protect `production`**: Console -> Branches -> `production` -> **Protect**. (Children then get fresh role
   passwords, and production cannot be reset or deleted.)
2. **YOU - create `staging-base`**: Console -> Branches -> **New branch** -> Parent: `production` -> choose **Schema only** ->
   name `staging-base` -> keep "Automatically delete branch after" **7 days** -> Create. Optionally set its compute to
   0.25-1 CU. (The Neon MCP `create_branch` cannot create schema-only branches.)
3. **YOU - connection strings for `staging-base`**: Console -> Connect -> branch `staging-base`, each of the six databases,
   the same role the app uses. Put them in `staging/.env.staging.base` (copy `.env.staging.example`). Also a fresh
   `JWT_SECRET` (`python -c "import secrets; print(secrets.token_urlsafe(48))"`). Never paste these into chat.
4. **ME - check, then seed**: `bash staging/scripts/guard.sh staging/.env.staging.base` must print `GUARD OK`
   (if the password equals production's, reset the role password on `staging-base` in the console and update the file), then
   `python staging/scripts/seed_synthetic.py --env-file staging/.env.staging.base`.
   It refuses non-empty databases, prints only row/OK lines, and writes the account passwords to `staging/credentials.txt`
   (git-ignored; open it yourself).
5. **YOU or ME (needs your explicit OK for ME) - create `staging-old` and `staging-new`** as children of `staging-base`
   (compute max 1 CU, auto-delete 7 days). Copy their connection strings into `staging/.env.staging.old` and
   `staging/.env.staging` yourself; guard both.
6. **ME - old production image on `staging-old`**: `docker compose -f staging/docker-compose.staging.yml --profile old up -d`
   then `python staging/scripts/regression.py http://localhost:7862 --credentials staging/credentials.txt --out staging/out/old`;
   stop it. (Runs on this PC against the remote branch; the API is localhost only.)
7. **ME - monolith on `staging-new`**: `--profile new`, same regression on `http://localhost:7861` -> `staging/out/new`; diff the two folders.
8. **ME - measurements**: startup time, container memory (`docker stats`), connections per database via `psql` on the staging URL,
   and the idle-connection behaviour (`SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE=0` trial) against Neon's autosuspend.
9. **YOU - frontend login**: `cd school-frontend; VITE_API_URL=http://localhost:7861 npm run dev -- --port 5174`; sign in with the
   admin, teacher and parent entries from `staging/credentials.txt`.
10. **ME - rollback drill and results**: swap/rollback of the image tag on this PC, then write `docs/modular-monolith-staging-results.md`.
11. **YOU - teardown**: delete `staging-old`, `staging-new`, `staging-base` (or let auto-delete do it), delete `staging/credentials.txt`
    and the `.env.staging*` files.

## Safety rules that stay in force

* Never use the Neon MCP tools `run_sql` / `get_connection_string` (they default to production and print secrets).
* No password or connection string goes through chat. `guard.sh` must pass before every start/seed.
* Staging ports bind to 127.0.0.1; one image at a time (RAM).

## Local proof (already done, no Neon involved)

Empty schema-only copies of the six databases -> `seed_synthetic.py --local` -> two identical copies -> old image and monolith:
* seed: 2 schools, 31 users, 120 students, 1,200 marks, 680 attendance rows, 120 fees, 80 payments, 12 notifications;
  sequences continue correctly; legacy-shaped rows (NULL `school_id`, blanks) are backfilled by the runners on start;
* monolith: starts, `ddl-auto: validate` passes, `regression.py`: **48 passed, 0 failed** (5 real logins, perimeter, roles,
  tenant isolation, 79-endpoint capture, create/delete flows);
* old image on its own identical copy: **43 passed, 5 "failed"** - exactly the intended differences (unknown route / `/actuator/env`
  without a token: 404 -> 401; anonymous health details hidden; wrong method 500 -> 405);
* diff of the 79 captured responses: **78 identical**, 1 differs (`GET /api/fees`: 500 -> 405);
* memory 337 MB, 2 connections per database.

## Learned on the real schema-only branch (2026-11-12)

* The real production schema has **no `attendance.student_id`** (a legacy column that exists only in the local dev database).
  The seed rolled back cleanly on it and was fixed. Lesson: local dev schemas drift from production; the schema-only branch is the truth.
* `seed_synthetic.py --reset` truncates every table of the six STAGING databases (only after `guard.sh` passes) so a failed run can be repeated;
  the credentials file is written before seeding so it always matches the seeded hashes.
* Run the orchestrator from the repo root: Git Bash cannot open absolute Windows paths that contain spaces.
* Children of `staging-base` inherit its role password (it is not a protected branch), so their env files can reuse it - copied locally
  by script, never through chat. Their endpoint hosts are non-secret and come from branch metadata.
* `staging-base` shows autoscaling 0.25-8 CU; create the children with max 1 CU.
