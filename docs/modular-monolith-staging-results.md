# Staging results (Option S: schema-only branch + synthetic data, run on real Neon)

Date: 2026-11-12. Branch `feature/modular-monolith`. Nothing pushed, merged or deployed. Production untouched:
`production` was only the *parent schema* of the staging branches and was never connected to.

## Setup actually used

| Branch | Role | Notes |
|---|---|---|
| `production` | untouched | now **protected** (children got fresh passwords; cannot be reset/deleted) |
| `staging-base` | schema-only root, seeded with synthetic data | 2 schools, 31 users, 120 students, 1,200 marks, 680 attendance, 120 fees, 80 payments, 12 notifications; its 7-day auto-delete had to be removed because Neon forbids children under an expiring branch |
| `staging-old` | child of staging-base, current production image `school-railway:9cbfa58` | compute 0.25-1 CU, suspend 5 min, expires 2026-11-19 |
| `staging-new` | child of staging-base, monolith `school-monolith:staging` (code `48d5315`+) | same limits, expires 2026-11-19 |

Both apps ran locally in Docker (127.0.0.1 only) against the remote branches. Every start was preceded by `guard.sh` = `GUARD OK`.

## Results

| Check | Result |
|---|---|
| Schema: monolith with `ddl-auto: validate` against the **real production schema** | **passes** (startup 36 s, healthy after 42 s from container start, over the internet to Singapore) |
| Startup runners on legacy-shaped rows | ran; backfilled 3 students, 3 fees, 2 payments, 3 attendance, 2 leave reasons, 2 notifications; non-fatal note that production has no `attendance.student_id` (same tolerance as the old image) |
| Real logins (super admin, admin, teacher, parent x2) | all 5 work on both images |
| Regression, monolith on `staging-new` | **48 passed, 0 failed** |
| Regression, old image on `staging-old` | 43 passed, 5 "failed" = exactly the intended differences (unknown route / `/actuator/env` unauthenticated: 404 -> 401; anonymous health details hidden; wrong method 500 -> 405) |
| 79 read-only endpoints, old vs new on identical resettable copies | **78 byte-identical**; 1 differs: `GET /api/fees` 500 -> 405 (intended) |
| Cross-module flows (parent login, delete student -> marks removed, leave -> notification) | pass on both |
| Tenant isolation (school-1 admin cannot read school-2 data) | pass |
| Known pre-existing findings at the time of this run | F5 (parent can read another child's attendance), F6 (two `Authorization` headers skip the ownership check; returns 0 rows) - both fixed afterwards, see the security review |
| Memory, monolith | 308 MB at start, 324 MB after the full regression (limit set to 700 MB); old image: 1.92 GB for its 8 JVMs |
| DB connections, monolith | 16 total at peak across the six databases (pool cap 3 each): auth 4, attendance 3, student 3, academic 2, fee 2, notification 2 |

## Neon idle behaviour (cost)

| Pool settings | Result on `staging-new` (suspend timeout 5 min) |
|---|---|
| Defaults (`minimum-idle 2`, `keepalive-time 30 s`) | compute stays **`active` indefinitely** while the app runs (still active >10 min after the last request) |
| `SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE=0`, `..._IDLE_TIMEOUT=60000`, `..._KEEPALIVE_TIME=0` (env vars only) | app leaves **0 client connections** (only Neon's own monitors); compute **suspended ~6.5 min after the last activity** |
| First request after suspension | 3.47 s (cold wake) vs 2.35 s warm: about **+1 s** |

Recommendation: ship the three variables in the production image/env, so the database can scale to zero when nobody uses the app.
(Measured with a 0.25-1 CU compute; the saving is the compute hours between uses.)

## Rollback drill (old production image on a database the monolith already ran against)

| Step | Result |
|---|---|
| Monolith -> old image `school-railway:9cbfa58` on the SAME database (`staging-new`) | old image serving after **34 s** (includes stopping the monolith) |
| Old image on the monolith-touched database | starts, logs in, same behaviour: 5 intended differences only; no schema or data problem |
| 5 endpoints differ from the earlier old-image capture | all five contain the leave/notification/parent records written by the monolith's regression flows (expected data, not a regression) |
| Old image -> monolith again | healthy after **17 s**; regression 37/37 |

Why it is safe: `ddl-auto: validate` means the monolith never changed the schema, and its startup runners are the same ones the old services ran.

## Post-fix validation (commit `599f1ad`, image `school-monolith:599f1ad` = `68e29a2f4b0d`, on `staging-new` only)

| Check | Result |
|---|---|
| Image built from the committed, clean tree (`.dockerignore` keeps `.env` out) | OK |
| `guard.sh` before deploy | `GUARD OK` |
| Healthy after deploy | 23 s (start 20.5 s) |
| Real logins: admin, teacher, parent | 3/3 |
| F5: parent reads own child 200; cannot read another student's attendance (403) / today (403) / school list (403); **cannot mark attendance (403, nothing written)** | pass |
| F5: teacher and admin attendance access still works | pass |
| F6: two `Authorization` headers -> 400; one header -> 200 | pass |
| Targeted total | **14 / 14** (`staging/scripts/targeted_f5f6.py`); repeated after the rollback test: 14 / 14 |
| Secrets in the container logs (DB password, JWT secret, 5 account passwords) | none |
| Not repeated by design: 48-test regression, 79-endpoint comparison, capacity | covered earlier; the fix changed 0 of 79 endpoint statuses locally |

### Rollback smoke test (old image on staging-new)

Old image `school-railway:9cbfa58` on the database the monolith had just used: auth reachable after **35 s** (including stopping the monolith), `/actuator/health` UP,
login 200 and `GET /api/students/classes` 200 (8 classes). Monolith restored in **20 s**, targeted checks 14/14 again.

## Open items

* Frontend login by you (admin, teacher, parent) with `VITE_API_URL=http://localhost:7861 npm run dev -- --port 5174` (start the monolith first: `docker compose -f staging/docker-compose.staging.yml --profile new up -d`).
* F5 / F6: fixed and verified on staging (above).
* Teardown: delete `staging-old`, `staging-new` (expire 2026-11-19) and `staging-base` (no expiry; must be deleted after its children), delete `staging/credentials.txt` and the `staging/.env.staging*` files and your Downloads `env (1).txt`.
* Production cutover (Phase 4/5) remains a separate decision.
