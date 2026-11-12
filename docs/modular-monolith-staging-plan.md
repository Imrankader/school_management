# Staging plan: modular monolith (Phase 3)

Branch `feature/modular-monolith` @ `48d5315`. Goal of staging: prove the monolith works on a **copy of the real
data** before anyone considers touching production. Nothing in this plan writes to production.

## What staging must prove (that local tests could not)

1. `ddl-auto: validate` passes against the **real** schema (the one `update` built over many releases).
2. The startup runners (backfills, constraint repairs) behave on real rows.
3. Real accounts and roles log in and see the same data as on the old stack.
4. Memory / connection / startup numbers hold with real data volumes and a network database (Neon), not localhost.
5. The container image starts and rolls back the way the release runbook expects.

## Facts about production that shape this plan (read from the env file's key structure only, no values)

* One Neon host serving all six databases, **direct** (non-pooler) connections -> **one Neon branch copies all six**.
* The prod env has no `BOOTSTRAP_*` variables, so the bootstrap runners are inert there; keep it that way in staging.
* The old image runs 8 JVMs; staging uses the new single-JVM image (`deploy/huggingface/Dockerfile`).

## Safety rules (apply to every step)

* Staging gets its **own `JWT_SECRET`** (tokens from staging must never validate on production, and vice versa).
* Before the first start, print only the **host and database name** of each of the six `*_DB_URL` values and confirm they
  are the staging branch's endpoint, not production's. One wrong URL means the startup runners run against live data.
* Staging never uses prod `.env`; it gets its own env file with the six branch URLs.
* Staging is reachable only by us: a different hostname, not linked from the live frontend.
* Anything that creates infrastructure (Neon branch, VM, DNS) is done by the account owner or approved explicitly first.

## Steps

### S1. Copy the data (Neon branch)
Create a branch of the production project (copy-on-write, in Neon's own storage; no data leaves Neon, and the parent
is not modified). It contains all six databases. Note the new endpoint host. Free plan: 10 branches/project, branch
compute counts against the 100 CU-hours/month. Delete the branch when staging ends.
*Alternative if branching is not available:* `pg_dump` into a local Postgres. That puts real student data on this
PC, so prefer the branch.

### S2. Schema gate (no traffic yet)
Start the new image against the branch with `ddl-auto: validate` (the default). Pass = every table/column the
entities expect exists. A failure lists the exact missing column: fix by matching the entity to production or by an
explicit reviewed migration, **never** by switching staging (or production) to `update`.
Then read the log for the runners (`SchoolIdBackfillRunner`, `RoleCheckConstraintRepairRunner`, the migration runners)
and confirm they finish without errors.

### S3. Old vs new on identical data
Same method as the local check, now on real rows: run the **current production image** (`school-railway:9cbfa58`)
against the branch, capture the read-only endpoints, stop it, start the monolith against the same branch, capture
again, diff. (Do not run both at once: the runners write.) Expected diff: only `GET /api/fees` 405 vs 500.
Needs a token for each role: sign staging-only tokens with the **staging** secret, using real user ids/emails from
the branch.

### S4. Real logins and the frontend
Point a non-production copy of the frontend (local `npm run dev`, or a Vercel *preview* deployment) at the staging
API and set `CORS_ALLOWED_ORIGINS` accordingly. Log in as a real admin, a teacher and a parent (use the branch's
data; the account owner types their own password, we never handle it). Walk: student list, fee class summary,
marks, attendance/leave, notifications, Excel import/export, parent portal.

### S5. Capacity numbers
With real volume: record startup time, steady RSS, p95 of the slowest endpoints, and connections per database
(`pg_stat_activity`). Known point to decide here: 6 pools x `minimum-idle: 2` + `keepalive-time: 30000` keep the Neon
compute awake around the clock, which defeats scale-to-zero and eats the free 100 CU-hours. Test
`SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE=0` (env only, no code change) and measure the first-request latency after idle.

### S6. Operations drill
Practice the release runbook with the new image: upload, `docker load`, swap by image tag, health check, and the
rollback (`docker run` of the previous tag). Time the swap. Confirm the new health check (`/actuator/health`) works
behind Caddy.

## Where to run it (decision needed)

| Option | Cost | Pros | Cons |
|---|---|---|---|
| **A. Oracle Always Free VM (Singapore)** | $0 | Doubles as the dress rehearsal for the free-hosting move; isolated from prod | Account + card verification; ARM image needs `linux/arm64` build (our image builds on JDK/Maven, so a multi-arch build works but must be tested); "out of capacity" retries |
| B. Local PC + Neon branch | $0 | Fastest, nothing to create but the branch | Not the real host (x86 vs ARM, network latency differs); PC is RAM-tight |
| C. Spare container on the current EC2 | small | Same host as prod | Touches production infrastructure (Caddy/security group) and shares its RAM; **not recommended** |

Recommendation: **S1-S4 on option B right away (cheap, answers the biggest risk), then S5-S6 on option A**, which is
also where the app is meant to live.

## Exit criteria (go / no-go for Phase 4)

* [ ] `validate` passes on the production-copy schema, runners clean.
* [ ] Old-vs-new diff on real data: only the documented 405 difference.
* [ ] Admin, teacher, parent, super-admin walk-through done on the frontend with no new error.
* [ ] Security matrix 45/45 against the staging URL.
* [ ] Startup and memory within the target host's limits (heap 320m, container < 450 MB).
* [ ] Rollback drill completed in < 5 minutes.
* [ ] Staging branch/VM deleted or parked.

## What I need from you

1. OK to create a Neon branch (or run the creation yourself in the Neon console, Singapore project) and tell me its endpoint host. I can do it via the Neon connector if you authorize it, and I would only ever create/delete the branch.
2. Choice of staging host: A, B, or "B first then A".
3. A real admin/teacher/parent account on production whose data you are comfortable seeing in staging (the branch contains real students' data; treat it as confidential).

## After staging (outline only)

Phase 4: security review, change `JAVA_TOOL_OPTIONS`/Hikari env in the production env file, backup (Neon snapshot or `pg_dump`), written rollback. Phase 5: maintenance window, swap by image tag with automatic rollback, smoke tests, 24 h watch. Both need explicit approval.
