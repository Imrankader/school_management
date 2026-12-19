# Board Results School Targeting Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Super Admin picks, per Board Result, whether it is shown to all schools or to one school, and can change that later.

**Architecture:** `board_results.school_id` already exists and is nullable (NULL = all schools). Reads already return "own school + NULL". So the work is: let Super Admin's edit set the school (backend), stop the boot backfill from turning NULL into school 1 (backend), and add the picker, column and filter to the Super Admin page (frontend).

**Tech Stack:** Spring Boot 3 / JUnit 5 / Mockito (academic-service, run inside the `school-app` monolith); React 18 + Vite; local Docker staging stack on Neon staging branches.

**Spec:** `docs/superpowers/specs/2026-11-18-board-results-school-targeting-design.md`

## Global Constraints

- Live customer data must not be touched. Everything runs on synthetic staging (`http://localhost:7861`); no push, no deploy, no commit without an explicit yes in chat.
- No database schema change and no manual SQL: `board_results.school_id` is reused; "All schools" stays stored as `school_id = NULL`.
- Roles other than SUPER_ADMIN keep their current school-scoped behavior unchanged (create, update, delete, read).
- Credentials in `staging/credentials.txt` are never printed or pasted anywhere.
- Maven: `C:\Users\yousuf.suhail_cloud-\.tools\apache-maven-3.9.16\bin\mvn.cmd -o` (offline, JDK 23). Staging Neon branch `staging-new` expires 2026-11-19.

## Review Focus

1. Editing a result from School A to "All schools" must store NULL (not 0, not left unchanged). Pinned in Task 1.
2. A school Admin must not be able to move or edit another school's result through the update call. Pinned in Task 1.
3. The boot backfill must stop touching `board_results` but keep backfilling the other six tables. Pinned in Task 2.
4. Editing a result whose school is not in the school list (deleted or inactive) must not silently show "All schools" in the dropdown, because saving would then widen who sees it. Pinned in Task 3.
5. A restart of the container must leave an "All schools" row as NULL. Pinned in Task 4.

---

### Task 1: Super Admin can set a result's school on edit

**Files:**
- Modify: `school-management/academic-service/src/main/java/com/school/academic/service/AcademicService.java` (board result section, around `updateBoardResult`)
- Modify: `school-management/academic-service/src/main/java/com/school/academic/controller/AcademicController.java` (`updateBoardResult`, plus a helper next to `verifyBoardResultRole`)
- Test: `school-management/academic-service/src/test/java/com/school/academic/BoardResultSchoolTargetingTest.java` (create; build the service with the same 7-argument constructor and mocks as `BoardResultByStudentTest`)

**Interfaces:**
- Produces: `public BoardResultDTO AcademicService.updateBoardResultAsSuperAdmin(Long id, BoardResultDTO dto)`. Finds the row by id only, copies the same fields as `updateBoardResult`, and sets `schoolId` from `dto.getSchoolId()` (null means all schools). Throws `com.school.common.exception.ResourceNotFoundException` when the id is missing. Runs under `@Transactional(transactionManager = "academicTransactionManager")`.
- Produces: `private void AcademicService.applyBoardResultFields(BoardResult existing, BoardResultDTO dto)` holding the field copy now inside `updateBoardResult`, used by both update methods.
- Produces: `private boolean AcademicController.isSuperAdmin(String authHeader)`: true only for a valid token whose normalized role is `SUPER_ADMIN`; false when `authHeader` is null.
- Consumes: existing `updateBoardResult(Long id, BoardResultDTO dto, Long schoolId)`, which stays school-scoped and must not change the row's school.

- [ ] **Step 1: Write the failing tests** in `BoardResultSchoolTargetingTest` (stub `repo.save(any())` to return its argument; dto needs board, standard, academicYear and a one-subject list):
  - `createStampsGivenSchoolAndLeavesNullForAllSchools`: `createBoardResult(dto, 3L)` saves `schoolId == 3L`; `createBoardResult(dto, null)` saves `schoolId == null`.
  - `superAdminUpdateMovesResultToAnotherSchool`: existing row has `schoolId` 1; dto `schoolId` 2; `updateBoardResultAsSuperAdmin(5L, dto)` returns a DTO with `schoolId == 2` and the saved entity has 2.
  - `superAdminUpdateWithNullSchoolMakesItAllSchools`: existing row `schoolId` 2; dto `schoolId` null; saved entity `schoolId` is null (assertNull).
  - `superAdminUpdateOfMissingResultThrowsNotFound`: `repo.findById(99L)` empty; `assertThrows(ResourceNotFoundException.class, ...)`.
  - `schoolScopedUpdateCannotMoveResultOrReachAnotherSchool`: `repo.findByIdAndSchoolId(5L, 3L)` returns a row with `schoolId` 3 and dto `schoolId` 9 → after `updateBoardResult(5L, dto, 3L)` the saved entity still has 3; and `repo.findByIdAndSchoolId(5L, 4L)` empty → `assertThrows(ResourceNotFoundException.class, ...)`.

- [ ] **Step 2: Run to verify they fail**

Run: `mvn.cmd -o -q -f school-management\pom.xml -pl academic-service -am test -Dtest=BoardResultSchoolTargetingTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: compile failure on `updateBoardResultAsSuperAdmin` (method not defined).

- [ ] **Step 3: Implement the service method** as specified in Interfaces; `updateBoardResult` keeps its lookup rules (by id when `schoolId` is null, else `findByIdAndSchoolId`) and never sets `schoolId`.

- [ ] **Step 4: Wire the controller.** In `updateBoardResult`, after `verifyBoardResultRole(authHeader, false)`: if `isSuperAdmin(authHeader)` return `ApiResponse.success("Board result updated", academicService.updateBoardResultAsSuperAdmin(id, dto))`; otherwise the existing call. Create and delete are unchanged.

- [ ] **Step 5: Run the tests, then the whole academic-service suite**

Run: the Step 2 command, then `mvn.cmd -o -q -f school-management\pom.xml -pl academic-service -am test -Dsurefire.failIfNoSpecifiedTests=false`
Expected: `BoardResultSchoolTargetingTest` 5 tests pass; no new failures in `BoardResultByStudentTest` or the rest of the module.

---

### Task 2: Boot backfill stops converting "All schools" into school 1

**Files:**
- Modify: `school-management/academic-service/src/main/java/com/school/academic/config/SchoolIdBackfillRunner.java` (`TABLES`, class comment)
- Test: `school-management/academic-service/src/test/java/com/school/academic/SchoolIdBackfillRunnerTest.java` (create)

**Interfaces:**
- Consumes: `new SchoolIdBackfillRunner(DataSource)` (Lombok `@RequiredArgsConstructor`, one `final` field).
- Produces: `TABLES` without `"board_results"`; a one-line comment there saying a NULL school on board results means "all schools" and must survive restarts.

- [ ] **Step 1: Write the failing test** `bootBackfillLeavesBoardResultsAlone`: mock `DataSource` → `Connection` → `Statement`; call `run()`; capture every string passed to `Statement.executeUpdate`; assert none contains `board_results` and that the list contains an `UPDATE marks ...` string and an `UPDATE exams ...` string (the other tables still backfill).

- [ ] **Step 2: Run to verify it fails**

Run: `mvn.cmd -o -q -f school-management\pom.xml -pl academic-service -am test -Dtest=SchoolIdBackfillRunnerTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: FAIL; `board_results` is found in the captured SQL.

- [ ] **Step 3: Remove `"board_results"` from `TABLES`** and add the comment; update the class comment from "7 tables" to "6 tables, board_results excluded on purpose".

- [ ] **Step 4: Run to verify it passes.** Same command. Expected: PASS.

---

### Task 3: Super Admin page: "Show to" picker, "Shown to" column, school filter

**Files:**
- Modify: `school-frontend/src/pages/superadmin/BoardResultsPage.jsx`

**Interfaces:**
- Consumes: `schoolService.listSchools()` → `{ success, data: [{ id, name, ... }] }` (from `school-frontend/src/services/schoolService.js`); `academicService.createBoardResult(data, schoolId)` (sends `schoolId` as a query parameter when truthy); `academicService.updateBoardResult(id, data)` (do **not** pass the third argument; the school travels in the body). Row objects carry `schoolId` (number or null).
- Produces: payload field `schoolId: number | null` on both create and update.

- [ ] **Step 1: Load schools.** State `schools` (default `[]`), fetched once on mount; on failure `addToast('Failed to load schools', 'error')` and the page still works with only "All schools".

- [ ] **Step 2: Form field.** Add `schoolId: ''` to `emptyForm()` (`''` means All schools). Add a `Show to *` select as the first field of the form with `<option value="">All schools</option>` plus one option per school (`value={s.id}`, label `s.name`). If `form.schoolId` is set and matches no listed school, render an extra option `School #{id} (not in school list)` so the dropdown keeps showing the truth. A one-line hint under it: "The school also needs the Board Results module switched on in its Modules." `openEdit` sets `schoolId: result.schoolId ?? ''`.

- [ ] **Step 3: Payload.** `schoolId: form.schoolId === '' ? null : Number(form.schoolId)`. Create: `academicService.createBoardResult(payload, payload.schoolId)`. Update: `academicService.updateBoardResult(editingId, payload)`.

- [ ] **Step 4: List.** Add a "Shown to" column after "Student Name" (`All schools`, the school name, or `School #id`); update every `colSpan` to 5. Add a filter select in the Saved Results card header (header gets `flexWrap: 'wrap'`): first option `All results` (value `''`), then `Seen by: {school name}` per school. Filtering rule: when a school is chosen, keep rows where `schoolId == null` or `String(schoolId) === filterSchool`, which is what that school's Admin and Parents see. The S.No numbering and the "N Results" badge use the filtered list. (My call, recorded in the spec's calls list.)

- [ ] **Step 5: Build check**

Run: `cd school-frontend; npm run build`
Expected: exit 0, no new warnings about this file. (The project has no frontend test runner; behavior is verified in Task 4.)

---

### Task 4: Verify on synthetic staging

**Files:**
- Create: `staging/scripts/board_results_targeting_check.py` (Python 3 standard library only; reads `staging/credentials.txt` without printing it)

**Interfaces:**
- Produces: `board_results_targeting_check.py run` and `board_results_targeting_check.py after-restart`, each printing PASS/FAIL per check and exiting non-zero on any FAIL.
- Consumes: staging app at `http://localhost:7861`; logins `POST /api/auth/login` for Super Admin and Admin of school 1, `POST /api/auth/parent-login` (digits-only phone) for the parents of school 1 and school 2; school IDs from `GET /api/auth/schools` as Super Admin. Staging has no Admin account for school 2, so school 2's view is checked through its Parent (same read path).

- [ ] **Step 1: Precondition.** Confirm Neon branch `staging-new` still exists (it expires 2026-11-19). If it is gone, stop and tell the user; do not create or extend branches without asking.

- [ ] **Step 2: Build and recreate staging with the new code.**

Run: `docker build -t school-monolith:staging school-management` then `docker compose -f staging/docker-compose.staging.yml --profile new up -d --force-recreate`
Expected: image builds, container healthy on 7861 (`GET http://localhost:7861/actuator/health` → UP). If the first start fails with `UnknownHostException`, start it again once DNS is ready.

- [ ] **Step 3: Write the check script; `run` does:** as Super Admin create `ZZ-TEST All` (no school), `ZZ-TEST S1` (school 1), `ZZ-TEST S2` (school 2); then assert, by name, that Super Admin sees all three; Admin 1 and Parent 1 see `All` + `S1` and not `S2`; Parent 2 sees `All` + `S2` and not `S1`; PUT `ZZ-TEST S1` as Super Admin with `schoolId` 2 → Parent 2 now sees it and Parent 1 does not; PUT it back to `null` → both parents see it; as Admin 1, PUT `ZZ-TEST S2` (another school's result) → rejected or not found, and Super Admin still sees it with school 2. Leave `ZZ-TEST All` in place; delete the other two.

- [ ] **Step 4: Run it.**

Run: `python staging/scripts/board_results_targeting_check.py run`
Expected: every line PASS, exit 0.

- [ ] **Step 5: Restart persistence.**

Run: `docker restart school-staging-app-new-1`, wait for health UP, then `python staging/scripts/board_results_targeting_check.py after-restart`
Expected: `ZZ-TEST All` still has `schoolId` null (PASS), then every `ZZ-TEST` row is deleted and the script confirms none remain.

- [ ] **Step 6: UI check against staging.** Start Vite with `VITE_API_URL=http://localhost:7861` on port 5174 (through Bash, as before) and use the synthetic Super Admin session helper from the scratchpad (`dev_session2.py`, serves sessions at 127.0.0.1:8091). On `/super-admin/board-results` check by page text and element queries: the "Show to" picker lists All schools + both staging schools; save a result for one school and see it in the "Shown to" column; Edit pre-fills that school; the filter narrows rows as described in Task 3; no console errors. At true phone width 360px (measure against 360, not the emulator's stretched `innerWidth`) there is no sideways scroll and the filter and form wrap. Take at most one desktop screenshot as evidence. Delete the test results created through the UI and stop Vite.

---

### Task 5: Hand over

- [ ] **Step 1:** Update `memory/board-results-design.md` (per-school targeting, NULL = all schools, the boot-backfill gotcha) and the `MEMORY.md` index line.
- [ ] **Step 2:** Report to the user: what changed, test results, and that going live needs a new backend image plus a frontend push, each needing their explicit yes. Offer the commit through the app's commit action; no commit, push or deploy happens before that. `alter_board_results.sql` is unrelated and stays out of any commit.
