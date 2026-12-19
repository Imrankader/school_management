# School Management Portal — Business Modules Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add the 9 remaining read-only business-module pages (Students, Staff, Attendance,
Daily Schedule, Finance, Examinations, Board Results, Notifications, Subscription) to the
management portal shell this plan's prerequisite builds.

**Architecture:** One thin, guarded GET controller per module, placed in the same backend
module as the existing service method it wraps (this is one monolith app, so cross-module
`@Autowired` injection of `ManagementAccessGuard` works everywhere), plus one new read-only
frontend page per module, added to the nav lookup table the shell already has a slot for.
Every module follows the exact same shape — Task 1 (Students) is the fully-worked template;
Tasks 2–9 give only what differs from it.

**Tech Stack:** Same as the foundation plan.

**Spec:** [docs/superpowers/specs/2026-12-04-school-management-portal-design.md](../specs/2026-12-04-school-management-portal-design.md)

**Prerequisite:** `docs/superpowers/plans/2026-12-04-school-management-portal-foundation.md`
must be complete — this plan consumes `ManagementAccessGuard`, the 17 permission-key
constants on `ManagementPermission`, and `ManagementLayout.jsx`'s nav lookup table.

## Global Constraints
- **Every `@SpringBootTest` integration test for this plan's controllers lives under
  `school-management/school-app/src/test/java/com/school/<original package>/...`** and runs
  via `mvn ... -pl school-app -am test -Dtest=...` — never under the owning service module's
  own `src/test` tree. Same ruling as the foundation plan (see its Global Constraints and its
  SDD ledger): only `school-app` has a Spring Boot entry point and the test starter dependency.
  Main controller source code still lives in each module as the per-task Files blocks say —
  only the test file's location and the `-pl` run target change.
- Every controller method here calls `managementAccessGuard.requirePermission(KEY)` as its
  first line — no module page's data is fetched before that check passes.
- `schoolId` passed to the wrapped service method comes from the `User` returned by the guard,
  never from a query parameter the frontend sends.
- No controller in this plan defines a POST/PUT/PATCH/DELETE mapping. If a page's data can't be
  fully built from an existing read-only service method, that is a stop-and-flag, not a reason
  to add one.
- Before wiring any module below, confirm the cited service method still has the exact
  signature given here (the foundation plan's builder-check already caught one case where a
  tempting method name was actually unscoped — re-verify, don't re-guess).

## Review Focus
1. Every module's query params must filter by the guard-resolved `schoolId`, never a value the
   request supplies — each task's test includes a cross-school attempt and asserts the foreign
   school's rows never appear.
2. A module whose permission is granted must still 403 the *other* 16 keys' endpoints — each
   task's test calls its own endpoint with a permission set that grants every key except its
   own, and asserts 403.
3. Pagination/filter parameters (class, section, date range) on each read endpoint must behave
   identically to the equivalent Admin endpoint's parameters — a task that silently drops a
   filter the Admin UI supports is a regression a user will notice immediately.
4. The Attendance module's two data sources (daily attendance and leave records) must both be
   reachable from one page without either requiring a permission the other doesn't have —
   confirm `REPORT_ATTENDANCE`/`MGMT_ATTENDANCE` gate both, not just one.
5. The Subscription page must never expose a write path to `updateSubscription` — only
   `getOwnSchool`-equivalent read access, even though the existing `SchoolService` class that
   owns that read method also owns the write one two methods away.

---

### Task 1: Students module (template for all others)

**Files:**
- Create: `school-management/student-service/src/main/java/com/school/student/controller/ManagementStudentsController.java`
- Create: `school-frontend/src/pages/management/ManagementStudentsPage.jsx`
- Modify: `school-frontend/src/services/managementPortalService.js` (add `getStudents(params)`)
- Modify: `school-frontend/src/layouts/ManagementLayout.jsx` (nav lookup table: add Students →
  `/management/students`, permission key `MGMT_STUDENTS`)
- Modify: `school-frontend/src/App.jsx` (add the route)
- Test: `school-management/school-app/src/test/java/com/school/student/ManagementStudentsControllerTest.java`

**Interfaces:**
- Consumes: `ManagementAccessGuard` (foundation plan Task 4), `StudentService.searchStudents(
  String search, String className, String status, String section, Pageable pageable, Long
  schoolId) -> Page<StudentDTO>` (existing, verified signature — **not**
  `getAllStudents()`, which ignores school and returns everyone).
- Produces: `GET /api/management/students?search=&className=&status=&section=&page=&size=`,
  guarded by `ManagementPermission.MGMT_STUDENTS`, response body `Page<StudentDTO>` (same shape
  the existing Admin students endpoint already returns, so the frontend can reuse its
  pagination-handling code).

- [ ] **Step 1: Write the failing tests**

```java
@Test
void returnsOnlyCallingSchoolsStudents() throws Exception {
    // seed one Active student in School A, one in School B; authenticate as a SCHOOL_MANAGEMENT
    // account for School A with MGMT_STUDENTS granted; call the endpoint; assert the response
    // contains School A's student and not School B's, even when `schoolId=<School B's id>` is
    // added to the query string by hand.
}

@Test
void rejectsWhenPermissionNotGranted() throws Exception {
    // same account, but with MGMT_STUDENTS not granted (or a different key granted instead);
    // call the endpoint; assert 403.
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn -o -q -f school-management/pom.xml -pl school-app -am test -Dtest=ManagementStudentsControllerTest`
Expected: FAIL (class doesn't exist).

- [ ] **Step 3: Implement the controller**

`@RestController @RequestMapping("/api/management/students")`, constructor-injects
`ManagementAccessGuard` and `StudentService`. Single `GET` method: call
`guard.requirePermission(ManagementPermission.MGMT_STUDENTS)` to get the `User`, then
`studentService.searchStudents(search, className, status, section, pageable, user.getSchoolId())`,
ignoring any `schoolId` the request might otherwise supply (there is no such parameter in this
method's signature — don't add one).

- [ ] **Step 4: Run tests to verify they pass**

Run: same command as Step 2. Expected: PASS.

- [ ] **Step 5: Build the frontend page**

`getStudents(params)` in `managementPortalService.js`: thin wrapper, same pattern as every
other service file in this project. `ManagementStudentsPage.jsx`: search box, class/section/
status filters, paginated table — reuse the exact look of the existing Admin `StudentsPage.jsx`
table/filscr components, but with no Add/Edit/Delete button anywhere in this file's JSX (not
hidden by a role check — simply never written).

- [ ] **Step 6: Manual verification**

Log in as the Task 9 (foundation plan) test management account with `MGMT_STUDENTS` granted,
confirm the Students page loads, filters work, and no write control is present anywhere on the
page or in the browser's network tab.

- [ ] **Step 7: Commit**

```bash
git add school-management/student-service/src/main/java/com/school/student/controller/ManagementStudentsController.java \
        school-management/school-app/src/test/java/com/school/student/ManagementStudentsControllerTest.java \
        school-frontend/src/pages/management/ManagementStudentsPage.jsx \
        school-frontend/src/services/managementPortalService.js \
        school-frontend/src/layouts/ManagementLayout.jsx school-frontend/src/App.jsx
git commit -m "feat: management portal Students page"
```

---

### Task 2: Staff module

Same shape as Task 1. Differences only:

- **Files:** `school-management/auth-service/src/main/java/com/school/auth/controller/
  ManagementStaffController.java` (main source — stays in auth-service); `ManagementStaffPage.jsx`;
  Test: `school-management/school-app/src/test/java/com/school/auth/
  ManagementStaffControllerTest.java` (per this plan's Global Constraints — run with
  `-pl school-app -am test -Dtest=ManagementStaffControllerTest`).
- **Service call:** `UserService.getStaffUsers() -> List<UserSummaryDTO>` — this method
  resolves its school implicitly via `resolveCallerSchoolId()` reading the authenticated
  principal, so it is safe to call as-is once the controller has authenticated as the
  `SCHOOL_MANAGEMENT` principal (the guard's status/role check happens first, same as every
  other task; this method needs no `schoolId` parameter threaded through).
- **Route:** `GET /api/management/staff`, gated by `ManagementPermission.MGMT_STAFF`.
- **Test specifics:** cross-school isolation test here means two `SCHOOL_MANAGEMENT`
  principals (one per school, both with `MGMT_STAFF` granted) each see only their own staff —
  since the method has no explicit schoolId parameter to tamper with, the test authenticates
  as each in turn rather than editing a query string.
- **Frontend:** list view (name, email, assigned class/section for teachers, designation N/A
  since this is staff not management accounts) — no birthday or edit controls.

---

### Task 3: Attendance module (daily attendance + leave records)

Same shape as Task 1. Differences only:

- **Files:** `school-management/attendance-service/.../controller/ManagementAttendanceController.java`;
  `ManagementAttendancePage.jsx`.
- **Service calls:** `AttendanceService.getAttendanceByDateAndType(LocalDate date,
  PersonType personType, Long schoolId) -> List<AttendanceDTO>` for daily attendance;
  `getAllLeaveRecordsEnriched(Long schoolId) -> List<LeaveRecordDTO>` and
  `getAllTeacherLeave(Long schoolId) -> List<TeacherLeaveRequest>` for leave.
- **Routes:** `GET /api/management/attendance?date=&personType=`,
  `GET /api/management/leave` — **both** gated by `ManagementPermission.MGMT_ATTENDANCE`
  (Review Focus item 4 — one permission key, two endpoints; do not introduce a second key for
  leave).
- **Frontend:** a date picker + person-type toggle for the attendance table, and a separate
  leave-records table (student + staff) on the same page or an adjacent tab — either layout is
  fine as long as both load under the single `MGMT_ATTENDANCE` permission check already done by
  `ManagementLayout.jsx`'s nav gate.

---

### Task 4: Daily Schedule module

Same shape as Task 1. Differences only:

- **Files:** `school-management/academic-service/.../controller/ManagementScheduleController.java`;
  `ManagementSchedulePage.jsx`.
- **Service calls:** `ClassScheduleService.getScheduledClassNames(Long schoolId) ->
  List<String>` then, per class name returned, `getForClass(String className, String section,
  LocalDate date, Long schoolId) -> List<ClassSchedule>`.
- **Route:** `GET /api/management/schedule?date=` — the controller itself does the two-step
  fan-out (class names, then per-class schedule) and returns one combined list, rather than
  exposing two endpoints; `date` defaults to today server-side when absent.
- **Implementation note:** before writing this task's code, open the existing Admin
  `DailySchedulePage.jsx` (or equivalent) and confirm it uses this same two-step sequence
  server- or client-side today — mirror whichever it does, so this page's behavior matches the
  Admin page's exactly rather than inventing a new sequence.
- **Frontend:** a date picker and a table grouped by class, mirroring the Admin Daily Schedule
  page's layout.

---

### Task 5: Finance module

Same shape as Task 1. Differences only:

- **Files:** `school-management/fee-service/.../controller/ManagementFinanceController.java`;
  `ManagementFinancePage.jsx`.
- **Service calls:** `FeeService.getClassBillingSummaries(Long schoolId) ->
  List<ClassBillingSummaryDTO>` for the collection-summary table;
  `getRecentPayments(int limit, LocalDate fromDate, LocalDate toDate, Long schoolId) ->
  List<RecentPaymentDTO>` for the recent-payments list.
- **Routes:** `GET /api/management/finance/summary`,
  `GET /api/management/finance/payments?limit=&fromDate=&toDate=` — both gated by
  `ManagementPermission.MGMT_FINANCE`.
- **Implementation note:** the design doc's brief also calls for an "Outstanding fees" view.
  Before this task is done, check whether `getClassBillingSummaries`'s existing
  `ClassBillingSummaryDTO` already carries a per-class outstanding figure (it very likely does,
  per the design doc's recon) or whether a per-student outstanding listing exists on a
  `FeeController`/`StudentFeeController` the existing Admin Fees page calls — use whichever
  already exists; do not add a new aggregation method to `FeeService` to get this plan's data,
  since every other module in this plan is pure reuse.
- **Frontend:** collection-summary table (student/class/total/paid/outstanding, per the design
  doc), recent-payments list with date-range and payment-method filters.

---

### Task 6: Examinations module

Same shape as Task 1. Differences only:

- **Files:** `school-management/academic-service/.../controller/ManagementExaminationsController.java`;
  `ManagementExaminationsPage.jsx`.
- **Service calls:** `AcademicService.getAllExams(Long schoolId) -> List<Exam>` for the exam
  list; `searchMarks(String className, String section, String examName, String subjectName,
  Long schoolId) -> List<MarkDTO>` for results drill-down.
- **Routes:** `GET /api/management/examinations`,
  `GET /api/management/examinations/marks?className=&section=&examName=&subjectName=` — both
  gated by `ManagementPermission.MGMT_EXAMINATIONS`.
- **Frontend:** exam list, with a drill-down into one exam's marks by class/section/subject.

---

### Task 7: Board Results module

Same shape as Task 1. Differences only:

- **Files:** `school-management/academic-service/.../controller/ManagementBoardResultsController.java`;
  `ManagementBoardResultsPage.jsx`.
- **Service call:** `AcademicService.getAllBoardResults(Long schoolId) -> List<BoardResultDTO>`.
- **Route:** `GET /api/management/board-results`, gated by
  `ManagementPermission.MGMT_BOARD_RESULTS`.
- **Implementation note:** this method's existing behavior already includes both the school's
  own results and ones shared with it (per this project's Board Results sharing design) — do
  not add filtering logic here; pass `schoolId` through and return what the service gives back,
  same as the existing Admin Board Results view does.
- **Frontend:** results table, following the existing Admin Board Results view's columns.

---

### Task 8: Notifications module

Same shape as Task 1. Differences only:

- **Files:** `school-management/notification-service/.../controller/ManagementNotificationsController.java`;
  `ManagementNotificationsPage.jsx`.
- **Service call:** `NotificationService.getAllNotifications(Long schoolId) ->
  List<NotificationDTO>`.
- **Route:** `GET /api/management/notifications`, gated by
  `ManagementPermission.MGMT_NOTIFICATIONS`.
- **Frontend:** a read-only list/feed, newest first, following whatever ordering
  `getAllNotifications` already returns.

---

### Task 9: Subscription module

Same shape as Task 1. Differences only:

- **Files:** `school-management/auth-service/.../controller/ManagementSubscriptionController.java`;
  `ManagementSubscriptionPage.jsx`.
- **Service call:** `SchoolService.getOwnSchool() -> SchoolDTO` (resolves the caller's own
  school implicitly, same implicit-resolution family as Task 2's `getStaffUsers()` — safe once
  authenticated as the `SCHOOL_MANAGEMENT` principal).
- **Route:** `GET /api/management/subscription`, gated by
  `ManagementPermission.MGMT_SUBSCRIPTION`.
- **Test specifics (Review Focus item 5):** add an explicit test asserting
  `ManagementSubscriptionController` has no method mapped to any HTTP verb other than `GET` —
  this is the one module whose owning service class (`SchoolService`) also has a write method
  (`updateSubscription`) two methods away, so the test exists to make the omission visible and
  permanent, not just incidental.
- **Frontend:** a read-only card showing `planType`, `subscriptionStart`, `subscriptionEnd` —
  no edit control.

---

## Self-Review Notes
- **Spec coverage:** all 9 portal modules the design doc lists under "Portal modules" (minus
  Overview and Report Centre, covered by the foundation and reports plans respectively) have a
  task here.
- **Step scan:** Tasks 2–9 omit the full test-code transcript Task 1 has, since each test is
  the same two assertions (isolation, permission-rejection) against a different endpoint — the
  "Interfaces"/differences block gives the exact method and route each one needs, which is
  sufficient per Task 1's worked example; this is a deliberate use of "reference another task,"
  not a gap.
- **Review Focus:** item 1 and 2 are generic across all 9 tasks (stated once, applied per
  task); item 3 is called out explicitly in Tasks 4 and 5 where a filter could silently go
  missing; item 4 is Task 3; item 5 is Task 9.
- **Proportion:** this plan is shorter than the foundation plan despite covering 9 modules
  because 8 of the 9 tasks are genuinely identical in shape to the 9th — expanding each to
  Task 1's full length would be a transcript, not a plan.
