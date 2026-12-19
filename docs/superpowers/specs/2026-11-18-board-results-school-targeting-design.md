# Board Results: Super Admin chooses which school sees each result

Date: 2026-11-18 · Size: small change · Status: awaiting approval

## Intent and why
Super Admin types in Board Results (toppers) and wants to decide which school they appear
in. Today a saved result has no school, so every school with the module switched on sees it.
The only control is the per-school Board Results module switch, which is all-or-nothing.

## Goals
- On **Add** and **Edit**, Super Admin gets a "Show to" dropdown: **All schools** or **one school**.
- The Saved Results list shows a "Shown to" column and a "Filter by school" dropdown.
- A school's Admin, Teacher and Parent see: results for their own school **plus** the
  "All schools" ones. This is how reads already work, so those screens do not change.

## Non-goals
- One result going to several schools (a later extension; would need a new table on live).
- Any change to the Admin or Parent Board Results screens or to the module switches.
- Gating the Parent tab by Super Admin's per-school switch (existing gap, separate task).

## Constraints
- Live customer data must not be altered. Build and test on synthetic staging only; nothing is
  pushed or deployed without an explicit yes in chat.
- No database schema change: `board_results.school_id` already exists and is nullable.
  "All schools" stays stored as `school_id = NULL`.

## Approaches considered
1. **One school or all (chosen).** Reuses the existing column; no manual SQL on live.
2. Several schools per result: tick any number of schools. Nicer to use, but needs a new join
   table on live Neon, applied by hand because the monolith runs `ddl-auto: validate`.
   Rejected for now; the user said "specific school".

## Findings that shape the work
- Creating with a school already works for Super Admin (the `schoolId` query parameter is
  stamped onto the row). Only the page lacks the picker.
- **Editing cannot move a result today.** `updateBoardResult` ignores the school, and with a
  school parameter it only finds rows already in that school. Super Admin edit needs to be
  allowed to set the school (or clear it to "All schools").
- **Latent bug that would defeat "All schools".** `SchoolIdBackfillRunner` lists
  `board_results` and runs on every boot (`UPDATE ... SET school_id = 1 WHERE school_id IS NULL`),
  and the monolith includes it. So every "All schools" row would silently become Default
  School after the next restart. The fix is to take `board_results` out of that list.
  Rows already moved to school 1 by earlier restarts cannot be told apart from genuine
  school 1 rows; Super Admin re-points them with Edit.

## Design
Backend (academic module):
- `AcademicController.updateBoardResult`: when the caller is SUPER_ADMIN, call a new service
  method that finds the row by id alone and sets `schoolId` from the request body
  (null = all schools). Every other role keeps the current school-scoped update, unchanged.
- `SchoolIdBackfillRunner`: remove `board_results` from `TABLES`, with a comment saying why.
- Reads and deletes unchanged.

Frontend (Super Admin Board Results page):
- Load schools with `schoolService.listSchools()`.
- "Show to" dropdown in the form (default **All schools**); on Edit it is pre-filled from the
  row. A small hint says the school also needs the Board Results module switched on.
- On create, pass the chosen school ID as the `schoolId` parameter; on update, send it in the
  body as `schoolId`.
- Table gets a "Shown to" column (school name, or "All schools") and a client-side
  "Filter by school" dropdown.

## Testing (synthetic staging only)
- Unit tests: Super Admin update moves a result between schools and back to "All"; a school
  Admin cannot move a result; the backfill no longer touches `board_results`.
- Staging run with two synthetic schools: one result for All, one for School A, one for
  School B. Admin A sees All + A, Admin B sees All + B, a School A Parent sees All + A.
  Restart the container and confirm the "All schools" row is still NULL.
- Edit moves a result and the right schools gain and lose it. UI check on desktop and a
  360px phone.

## Going live (separate approval)
Needs both a new backend image (the edit change and the backfill fix) and a frontend push.
No manual SQL. Rollback is the previous image `school-monolith:ea63e7d` and the previous
Vercel deployment.

## Calls I made (not agreed in chat)
- Edit can change a result's school.
- The "Filter by school" dropdown on the list.
- Removing `board_results` from the boot backfill.
