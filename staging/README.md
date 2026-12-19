# Staging (local PC + Neon staging branches)

**Status: Option S (schema-only + synthetic) chosen. Follow [`RUNBOOK.md`](RUNBOOK.md). No Neon branch exists yet - it waits for you to protect `production` and create the schema-only branch.** The masked-copy material below is Option M, kept as a tested alternative only.

> **Read first: [`docs/modular-monolith-staging-security-review.md`](../docs/modular-monolith-staging-security-review.md).**
> The security review changed this plan: (1) protect the `production` branch before anything is created (otherwise child
> branches inherit production's passwords); (2) do NOT use the Neon `run_sql` / `get_connection_string` tools (they default
> to production and print secrets) - masking/seeding goes through `psql` on a `guard.sh`-checked URL, and you copy the
> staging connection strings from the console yourself; (3) **recommended: schema-only branch + synthetic data (Option S)**;
> the masked-copy flow described below is Option M and is built and tested (`staging/sql`, `staging/scripts`). Everything in this folder is local and was tested
without any production or Neon contact.

## Resources (exact)

| Where | What | Notes |
|---|---|---|
| Neon project `school-management` (`damp-fire-43422559`, Singapore, PG 18, Launch plan) | branch `production` (`br-summer-base-b3b9t0xe`, 77 MB, **primary, not protected**) | Source only. Staging never connects to it. |
| same project | **new** `staging-base` (child of `production`) | Masked once; golden copy. No application connects to it. |
| same project | **new** `staging-old`, `staging-new` (children of `staging-base`) | One per app; each resettable to `staging-base` in seconds. |
| Local Docker | `school-monolith:staging` (= 48d5315), `school-railway:9cbfa58` (current production image), `postgres:18-alpine` as the `psql` client | All already on this PC. |
| Not touched | project `kitchenbay-db` (a different app) | |

## Branch strategy

```
production (live, untouched)
   '-- staging-base   created from production's current head, masked, verified, endpoint suspended
          |-- staging-old   <- production image 9cbfa58   (reset from staging-base before each pass)
          '-- staging-new   <- school-monolith:staging    (reset from staging-base before each pass)
```
* Old and new each get an identical, resettable copy, so a pass can never contaminate the next one.
* `staging-old` / `staging-new` are created **after** masking, so they never contain unmasked rows.
* Reset = Neon "reset from parent". Teardown = delete `staging-old`, `staging-new`, then `staging-base`.

### Neon operations I will use (and nothing else)
`create_branch` (explicit parent ids), `describe/list` (read-only), `psql` **only on a guard-checked staging-* URL** (never the
MCP `run_sql`, which defaults to production), `reset_postgres_role_password` **only on staging-* branches**, `update_postgres_endpoint`
(staging-* compute cap), `reset_from_parent` (staging-old/new only), `delete_branch` (staging-* only).
Never: any write, reset, restore, delete, role or endpoint change on `production`.

## Privacy safeguards

* **Masking runs inside Neon from this PC (`psql`), before any application or test touches the branch.** No row is
  downloaded; verification queries return counts only, never values.
* Masked values are a pure function of the row id (`Student 107`, `ADM107`, `user25@staging.invalid`), so the same
  student/teacher has the same masked identity in all six databases and cross-module flows still work. No
  mapping table of real values is kept anywhere.

| Data | Masking |
|---|---|
| students: name, admission no., address, father/mother/guardian names, 5 phone columns, photo, parent `password_hash` | `Student <id>`, `ADM<id>`, `Address <id>`, `Father/Mother/Guardian of <id>`, synthetic numbers unique per id/column, photo `NULL`, hash replaced |
| students: date of birth, blood group | birth date generalised to July 1 (age preserved); blood group replaced by a synthetic value |
| users (staff + parents): name, email, password, date of birth (assigned class kept) | `Admin/Teacher/Parent <id>`, `user<id>@staging.invalid`, unusable hash, birth date generalised to July 1. **No real password works in staging.** |
| auth audit log: actor/target email, details | masked consistently with users; details cleared |
| academic: marks/board-result student name + admission no., board-result photo/school name/phone/area/pincode, remarks, class-schedule teacher names | derived from student id / `Teacher <n>`; photo and free text cleared |
| attendance: leave reason, review note, recorded_by, teacher names | masked / cleared |
| fee: student name + admission no., payment note | derived from student id; note cleared |
| notification: message text (may contain names) | `Notification <id>` (audience, date, target id kept) |
| Kept (needed to test behaviour): class, section, gender, blood group, fee amounts, marks, dates, role | |

* Post-mask **assertions** (must all be 0 before any app starts): rows whose name/email/phone columns don't match the
  masked pattern, any `@` outside `@staging.invalid`, any non-null photo, any password hash not equal to the staging hash.
* **Staging accounts**: 1 admin, 1 teacher, 1 parent are *created* in `staging-base` with generated passwords written to
  the git-ignored `staging/credentials.txt` (never printed in chat, never committed). Real users cannot log in.
* Residual risk: before masking finishes, `staging-base` holds a copy of real data inside the same Neon account that
  already holds it (and Neon keeps ~24 h of history for that branch). Mitigation: mask immediately, reset the branch
  role password first, delete the branches after testing.

## Secrets and isolation

* Staging gets its own `JWT_SECRET` (random 48+ chars) and its own DB role password (reset on the staging branch only).
* `scripts/guard.sh <env-file>` must print `GUARD OK` before anything starts. It rejects: placeholder values, a password
  or JWT secret equal to production's, any production endpoint (pooler or direct), URLs without `sslmode=require`, the
  six URLs not sharing one staging endpoint, short secrets, and any `BOOTSTRAP_*` variable.
  Tested against 8 synthetic cases (1 pass, 7 correct failures). It reads production's `.env` only to compare, never prints it.
* Containers bind to `127.0.0.1` only, read only `.env.staging` / `.env.staging.old`, and run one at a time (RAM).

## Cost estimate (Launch plan; rates from third-party 2026 summaries, confirm in the Neon billing page)

| Item | Estimate |
|---|---|
| Branches: 4 in total (production + 3) | within the 10 included: $0 |
| Compute: 3 staging endpoints, cap 1 CU, ~10 active hours total | ~$1 expected, ceiling ~$3.5 (at ~$0.11 per CU-hour) |
| Storage: 77 MB base, copy-on-write; masking + tests add < ~0.3 GB for a few days | ~$0.10 |
| Production impact | none: staging has its own compute endpoints; production's storage/compute unchanged |
| **Total** | **≈ $1-2, worst case < $5, then ~$0 after teardown** |

## What happens after you approve (maps to your steps 3-12)

1. Create `staging-base`; immediately reset its role password; cap its compute at 1 CU.
2. Run masking + staging-account creation + assertions; suspend its endpoint.
3. Create `staging-old` and `staging-new` from `staging-base`; cap compute; write `.env.staging*`; run `guard.sh`.
4. `school-monolith:staging` on `staging-new`: verify 6 datasource connections and `ddl-auto: validate` (first run on PG 18), runner logs.
5. Reset, then old image on `staging-old`: capture read-only endpoints; stop. New app on `staging-new`: capture; diff.
6. Security matrix (45 checks), cross-module flows, role walk-through on masked data.
7. Local frontend (`VITE_API_URL=http://localhost:7861`) login as the three staging accounts.
8. Measure RAM, startup time, connections per database (`pg_stat_activity`).
9. Rollback drill with the real images; write results to `docs/modular-monolith-staging-results.md`.
10. Teardown on your word.

Not done in staging: push, merge, PR, any deployment, any production change.
