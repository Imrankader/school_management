# Staging security review (before any Neon branch is created)

Branch `feature/modular-monolith`. Nothing in Neon was created, reset, deleted or modified. All tests ran on local
clones of the dev databases. Neon facts come from Neon's own docs (read through the connector) and read-only
project metadata.

> **Decision recorded: Option S (schema-only + synthetic).** The synthetic seed, the account creation and an HTTP regression were built and proven locally; see `staging/RUNBOOK.md`. The sections below remain the reasoning.

## Decision summary

| Question | Answer |
|---|---|
| Is it safe to create the three staging branches **as currently planned** (copy of production, then mask)? | **Not yet.** Do the 3 prerequisites below first. |
| Is synthetic data safer than a masked copy? | **Yes. Recommended for this first round** (Option S). The masked-copy pack is built and tested, and stays available as Option M. |

Prerequisites before any branch is created: (1) protect the `production` branch (Neon console, 1 click); (2) you, not
me, copy the staging connection strings from the console into the git-ignored `staging/.env.staging*` files; (3) choose
Option S or Option M.

## Security findings

| # | Severity | Finding | Evidence | Action |
|---|---|---|---|---|
| F1 | High (process) | Neon tools `run_sql` and `get_connection_string` **default to the default branch = production** when `branch_id` is omitted. One omitted argument would run SQL on production. | Tool definitions | Never use them. Mask with `psql` and a guard-validated staging URL; every other call passes explicit branch ids; protect production (F2). |
| F2 | Medium | `production` is **not protected**, so a child branch **inherits the same role passwords** as production. Protecting it makes Neon generate new passwords for children automatically, and blocks reset/delete of production. | Branch list (`protected:false`); Neon docs, "Protected branches" | Protect `production` first (Launch allows 2 protected branches). No data change. |
| F3 | Medium | Tools that return secrets put them **in this chat transcript**: `get_connection_string`, `reset_postgres_role_password`. A password inherited from production would be exposed. | Tool definitions | You copy staging credentials from the console into git-ignored files; I only see `guard.sh` output (endpoint id + database name). |
| F4 | Medium | With a masked copy (Option M), pre-masking data stays reachable on the `staging-base` timeline for the **history window = 1 day** (Time Travel, branching from past states). Deleted branches are soft-deleted and recoverable. | Project `history_retention_seconds=86400`; Neon docs "History window" | Option S avoids it. For Option M: mask immediately, set a branch expiry, delete after testing, accept that the audience equals production's (same project/account). |
| F5 | Medium (pre-existing) | `GET /api/attendance/person/{type}/{id}` and `/today/{type}/{id}` have **no ownership check**: a PARENT of student 107 read 5 attendance rows of student 9101 (same school) with a normal request. | Live test on masked clone; `AttendanceController` lines 69-86 | **FIXED** on this branch: a PARENT may read only the attendance of the child in their token; the school-wide `today/{type}` and `summary` lists are ADMIN/TEACHER/SUPER_ADMIN only. Also found and fixed in the same controller: `POST /api/attendance` had no role check (a parent's request wrote a record, HTTP 201); it is now ADMIN/TEACHER only. 10 unit tests + 11 regression checks. |
| F6 | Low (pre-existing) | Sending `Authorization` twice defeats the parent-ownership check on `GET /api/academic/marks/student/{id}` (403 -> 200) because the joined header no longer parses. **No data is exposed**: the school-scoped query receives `school_id = NULL` and returns 0 rows, including across schools (tested with a synthetic school-2 mark). Other endpoints return 401. | Live test | **FIXED** on this branch: `SingleAuthorizationHeaderFilter` in the perimeter answers 400 to any request with more than one `Authorization` header (4 unit tests, 2 regression checks). (The review agent's wording "read marks for any student in any school" was overstated; the test shows otherwise.) |
| F7 | Low (pre-existing) | Application logs contain personal data: parent phone on login (`UserService:329`), user e-mail on password reset (`:390`), full notification text (`NotificationService:54`), and exception messages that can carry DB key values (`Key (x)=(value)`) which the student handler also returns to the client on 500. **No password, token or secret is logged anywhere** (grep of all log statements). | Code audit | Staging shows masked values only. Production logs are a separate cleanup. |
| F8 | Info | Independent code review of `git diff 9cbfa58..HEAD` found **no exploitable vulnerability introduced by the migration**; it traced the bypass attempts listed in its report. | Review agent | None. |
| F9 | Info | Neon IP Allow is a Scale-plan feature, so "staging cannot reach production" cannot be a network rule on Launch. It rests on endpoint/credential/secret separation (below). | Neon docs | Accepted; use F2 + `guard.sh`. |
| F10 | Info | My first masking list missed `users.date_of_birth` and treated `blood_group` as kept. Found while building the coverage gate, now masked. This is exactly the failure the gate prevents in production (any new/legacy column aborts the run). | Coverage gate | Fixed + tested. |

## Your 10 questions

1. **Masking SQL inspected.** `staging/sql/mask_<module>.sql` x6, generated from `gen_mask.py`. Each is ONE transaction: coverage gate -> masking -> table assertions -> generic sweep of every text column. Any failure rolls back and the data stays unmasked; apps must not start until it prints `MASK_OK`.
2. **Coverage.** All 23 tables of all 6 databases. 48 columns masked, 2 date columns generalised, 53 text columns and 16 operational dates deliberately kept (listed below). The gate fails on ANY table, text, bytea, json, array or date column that is not classified, so a legacy column in production that is absent locally aborts the run instead of leaking.
3. **FKs, triggers, sequences, cross-DB references.** Local schema (same entities that created production): 0 triggers, 0 views, 0 functions, 1 real foreign key (`board_result_subjects -> board_results`, key columns untouched), sequences untouched (ids never change). Cross-database links are logical numeric ids (`student_id`, `school_id`, `parent_id`, `teacher_id`, `target_student_id`), unchanged. Denormalised names/admission numbers are derived from `student_id`, verified: one student present in 3 databases masks to the identical `Student 9001 / ADM09001` in students, fees, marks and board_results.
4. **What remains** (Option M): class/section/gender; marks, grades, exam dates (educational); fee totals, paid/pending, payment dates and methods (financial); attendance statuses and leave dates; roles, teacher class assignments; school ids, plan type, subscription dates; created/updated timestamps; birth **year** (July 1 of the real year). Health: blood group replaced with a synthetic value; leave reasons and notes cleared. These are tied only to pseudonyms, but they are real behaviour of real people. Option S removes all of it.
5. **Neon history after masking.** Yes: see F4. Within 1 day, a branch or Time Travel query at an earlier timestamp on `staging-base` can show unmasked rows; production itself always has them. Children created after masking cannot see before their creation point.
6. **Do staging password resets affect production?** No. Neon: "roles belong to a branch… Resets are branch-scoped." But by default a child starts with production's passwords (F2), so reset immediately or protect production first.
7. **Can staging reach production?** Not by configuration: distinct endpoint host, distinct credentials (F2), distinct JWT secret, `guard.sh` refuses any overlap (8 synthetic cases tested). Not by network rule (F9). So "will not by construction", not "physically cannot".
8. **Logs.** F7. Add `SPRING_JPA_SHOW_SQL=false`, no DEBUG; never run `docker compose config` un-quieted or paste `docker inspect` (both print env secrets); credentials never go through the chat (F3).
9. **Repeatable, zero unmasked records before startup.** Proven on clones: all 6 scripts `MASK_OK`; a second run leaves every database byte-identical; two independent clones give identical results; 0 of 318 original sensitive values survive anywhere in any text column (including planted blank/odd/free-text rows); 5 negative tests all fail closed (new column, new table, removed masking statement, phone left in free text).
10. **Synthetic vs selected production values.** Prefer synthetic (Option S). See below.

## Exact masking coverage (generated from the scripts)

| Module DB | Tables | Masked cols | Dates generalised | Kept text cols | Kept dates |
|---|---|---|---|---|---|
| auth | 6 | 9 | 1 (`users.date_of_birth`) | 11 | 3 |
| student | 1 | 14 | 1 (`students.date_of_birth`) | 3 | 1 |
| academic | 8 | 15 | 0 | 21 | 3 |
| attendance | 5 | 5 | 0 | 12 | 6 |
| fee | 2 | 4 | 0 | 4 | 2 |
| notification | 1 | 1 | 0 | 2 | 1 |
| **Total** | **23** | **48** | **2** | **53** | **16** |

Masked: user/staff/parent names + e-mails + password hashes; audit-log e-mails + details; school names; vacancy title/description;
student name, admission no., address, father/mother/guardian names, 5 phone numbers, photo, parent password hash, blood group;
board-result name, admission no., photo, school name/phone, area, pincode; marks name, admission no., remarks; class-schedule teacher names;
homework title/description; class/subject descriptions; leave reasons/notes/recorded-by; teacher-leave names/reasons; fee name, admission no., description; payment notes; notification text.
Numeric/boolean/timestamp columns (ids, amounts, marks, flags, created/updated) are kept and listed in the script for review; they are not PII on their own.

## Recommendation: synthetic data (Option S) for round 1

* Neon **schema-only branch** (Beta) of `production`: exact production schema (the thing `validate` must be tested against, including legacy columns) with **zero rows**. It is an independent root branch with no shared history, so F4 disappears. Root-branch allowance on Launch is 5.
* Seed it with a fixed-seed synthetic generator (not yet written): 2 schools, ~150 students, parents, teachers, fees/payments, marks, attendance, notifications, plus rows shaped like legacy data (null `school_id`, blank phones) to exercise the startup runners. Create `staging-old` / `staging-new` as normal children of it (reset-from-parent works for children).
* The masked-copy pack remains available (Option M) if a specific real-row edge case needs it; it would then need separate approval.
* Trade-off: you lose realistic distributions of real rows; you gain no personal data in staging at all, no history exposure, simpler approvals.
* Note: the Neon MCP `create_branch` cannot create schema-only branches; that single step is a console action by you ("New branch -> Schema only", set auto-delete).

## Remaining risks

1. Production schema may differ from the local dev schema (legacy columns). Mitigation: the coverage gate (Option M) or the schema-only branch (Option S) shows the truth before any app starts.
2. Postgres 18 in Neon vs 16 locally: first run on 18 may surface a Hibernate/driver difference.
3. Staging accounts (admin / teacher / parent) are **not built yet**; the parent-login path needs a staging student with a known phone + password. To do after you choose A/B.
4. F5 and F6 are live in production today, independent of this migration.
5. Real data exists in `staging-base` for minutes between branch creation and `MASK_OK` (Option M only).

## Final approval checklist

* [ ] Production branch **protected** in the Neon console (so children get fresh passwords, production cannot be reset/deleted).
* [ ] Decision: **Option S** (schema-only + synthetic, recommended) or Option M (masked copy).
* [ ] You create the branch(es) in the console with **auto-delete 1-7 days**, and copy each connection string into `staging/.env.staging` and `staging/.env.staging.old` yourself (never into chat).
* [ ] `staging/scripts/guard.sh` prints `GUARD OK` for both files (staging endpoint only; distinct password and JWT secret).
* [ ] I never call `run_sql` / `get_connection_string`; masking/seeding goes through `psql` on the guard-checked URL.
* [ ] Option M only: `mask_*.sql` all end `MASK_OK`, zero warnings, before any app starts; capture the output.
* [ ] Option S only: synthetic seed reviewed and tested locally first.
* [ ] Staging containers bind 127.0.0.1; logs not shared; branches deleted at the end.
* [ ] F5 (attendance ownership) and F6 (duplicate header) scheduled as separate fixes.

## Test evidence (local)

`bash staging/scripts/test_mask_local.sh` -> **15 passed, 0 failed**. App on masked clones: startup 17 s, 6 persistence units,
`validate` passes, security matrix 45/45, cross-module flows identical to unmasked, read-only capture identical status histogram.
