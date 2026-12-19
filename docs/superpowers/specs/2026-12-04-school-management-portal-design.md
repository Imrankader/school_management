# School Management Portal (read-only stakeholder portal)

Date: 2026-12-04 · Size: project · Status: awaiting approval

## Intent and why
Schools have non-admin stakeholders — Correspondent, Chairman, Owner, Principal, Headmaster,
others — who want visibility into students, staff, attendance, finance, exams and results
without being able to change anything. Today the only logins are SUPER_ADMIN, ADMIN, TEACHER,
PARENT; giving a stakeholder an ADMIN login would also hand them every write operation. This
adds a fifth, strictly read-only role that Super Admin provisions per school, with Super Admin
controlling exactly what each individual account can see, download, and view in unmasked form.

## Goals
- New technical role `SCHOOL_MANAGEMENT`. A separate free-text/fixed-list "designation" field
  (Correspondent / Chairman / Owner / Principal / Headmaster / Other) is stored per account for
  display only — it drives no logic.
- Super Admin creates, lists, suspends/reactivates, and revokes these accounts from a new
  "Management Accounts" page; each account is assigned to exactly one school.
- Super Admin configures three independent permission axes per account: which modules are
  **visible**, which modules' **reports** can be downloaded, and whether **sensitive data**
  (contact details, individual fee/outstanding figures) shows unmasked.
- A dedicated read-only portal (`/management/*`) with: Overview, Students, Staff, Attendance,
  Daily Schedule, Finance, Examinations, Board Results, Notifications, Subscription, Report
  Centre — only the modules an account is permitted to view appear in its navigation.
- Report Centre produces the 12 reports listed in the brief as PDF and/or Excel.
- Every management-account lifecycle action, permission change, report download, and sensitive
  view is written to the existing audit log.
- Every existing ADMIN/TEACHER/PARENT/SUPER_ADMIN flow keeps working unchanged.

## Non-goals (this round)
- Emailed invitations / self-service password setup. Super Admin sets the initial password
  directly, the same way Staff Accounts creation works today. (Confirmed default — no
  email/SMTP infrastructure exists anywhere in this codebase yet; building one is its own
  project.)
- Field-by-field sensitive-data permissions. One `SENSITIVE_DATA` flag per account for v1,
  covering: phone numbers and home addresses on Student/Staff profiles, and individual
  student/family fee and outstanding figures (aggregate totals always show regardless).
  Splitting this into per-field toggles is a clean later extension of the same table.
- Changing `SchoolModuleToggleService` or `FeatureToggleService`. Those keep gating
  ADMIN/TEACHER/PARENT exactly as they do today; the new per-account permission table is
  independent, not a replacement.
- Load/performance testing infrastructure (no such harness exists in this project today;
  flagged as a gap, not something this adds).

## Anti-goals
- Nothing in this portal may ever call a POST/PUT/PATCH/DELETE business endpoint. If a page
  can't be built read-only, it doesn't ship in v1.
- A `SCHOOL_MANAGEMENT` account must never see or download another school's data, regardless
  of what a request parameter claims.

## Constraints (from the live codebase)
- Production runs Hibernate `ddl-auto: validate`. Every new column/table goes through
  `ModuleJpa.addColumnIfMissing` / `runIdempotentDdl` in the owning module's
  `*PersistenceConfig`, same as every other schema change in this project.
- `RoleCheckConstraintRepairRunner` (auth-service) reinstalls a Postgres CHECK constraint
  listing all role values on every boot. Adding `SCHOOL_MANAGEMENT` to the `Role` enum without
  adding it to that literal list breaks every insert of that role at the DB layer — these two
  must change together.
- `PerimeterSecurityConfig` is an allowlist (`.requestMatchers(...).hasRole(...)`), not an
  exhaustive switch — adding a role is additive and safe for existing rules.
- Audit logging already exists: `AuditLogEntry` / `AuditLogRepository`, written today via
  `UserService.logAudit(action, targetEmail, targetRole, details)`. Reused as-is.
- Apache POI (Excel) is already a dependency in fee-service, student-service and
  academic-service, with established builder patterns (e.g. `FeeExcelService`). No PDF library
  exists anywhere in the stack (backend or frontend) — this is new.
- No email/SMTP capability exists anywhere in the stack.
- Nothing on `User` tracks account status today (no `enabled`/`active` column at all).

## Approaches considered

**1. Where new read endpoints live.**
   - *(a)* Widen existing ADMIN-only controllers' security matchers to also accept
     `SCHOOL_MANAGEMENT`, adding permission checks inline.
   - *(b, chosen)* New, dedicated `/api/management/**` controllers in `school-app`/auth-service
     that call the **same underlying service-layer methods** the ADMIN controllers call
     (`StudentService.getAllStudents(...)`, `FeeService.getClassBillingSummary(...)`, etc. —
     direct Java calls, since this is a monolith now) — but never touch the ADMIN controllers
     or their security matchers at all.

   Chosen because the brief's hardest requirement is "reject unauthorized write operations" and
   "preserve existing Admin... functionality." Touching a dozen existing ADMIN controllers to
   thread a new role through them risks loosening something on the write side by accident.
   Reusing the service layer instead of the HTTP layer satisfies "reuse existing APIs" at the
   business-logic level while keeping 100% of the new surface area read-only by construction —
   there is no write method for these new controllers to accidentally expose.

   **Verified, not illustrative, for the methods named below** — but this codebase mixes two
   scoping conventions and getting it wrong per-module would recreate exactly the cross-school
   leak the Anti-goals section forbids:
   - Some service methods take an explicit `schoolId` parameter that the controller resolves
     from the JWT and passes in (e.g. `StudentService.searchStudents(search, className, status,
     section, pageable, schoolId)` — **not** `getAllStudents()`, which takes no schoolId and
     returns every school's students; `FeeService.getClassBillingSummaries(schoolId)`).
   - Others resolve it implicitly from the security context via
     `UserService.resolveCallerSchoolId()` (e.g. `getStaffUsers()` — safe to reuse as-is since
     it's role-agnostic and will resolve to whichever school the calling
     `SCHOOL_MANAGEMENT` principal belongs to).
   Rule for every module in Phase 4, stated once so it isn't missed per-module: before wiring a
   `/api/management/**` controller to any service method, confirm which of these two
   conventions it uses and that it is the whole-school (ADMIN-equivalent) method, never an
   unscoped all-schools method or a single-class TEACHER-equivalent one. Budget this check as
   part of each module's task, not as a one-time audit at the start.

**2. Permission storage shape.**
   - *(a)* Three fixed boolean columns per module (hardcoded columns for 11 modules × 2 axes).
   - *(b, chosen)* One generic table, `management_permissions(user_id, permission_key,
     allowed)`, mirroring the existing `FeatureToggle`/`SchoolModuleToggle` "(scope, key) →
     bool" pattern, just scoped by `user_id` instead of `role`/`school_id`.

   Chosen for consistency with how this codebase already models toggles, and because it's
   trivially extensible (sensitive-field splitting later is just more keys, not a schema
   change). **Important flip from the existing convention**: those two existing tables treat
   an absent row as *enabled* (opt-out). This new table treats an absent row as **denied**
   (opt-in) — a brand-new `SCHOOL_MANAGEMENT` account starts with nothing visible until Super
   Admin explicitly grants it, matching "Configure permissions independently for every
   account."

**3. Dashboard aggregation.**
   - *(a)* Mirror `AdminDashboard.jsx`'s pattern: the frontend fires several parallel calls to
     existing endpoints and assembles stats client-side.
   - *(b, chosen)* One new `GET /api/management/dashboard` endpoint that calls the same several
     service methods in-process and returns one combined, already-permission-filtered DTO.

   `AdminDashboard.jsx`'s pattern dates from when these were separate microservices reachable
   only over HTTP; in the monolith, one in-process aggregate call is simpler for the frontend
   and lets permission filtering (which stats appear at all) happen once, server-side, instead
   of being re-implemented in the browser.

## Data model (new)
- `users` (existing table): add nullable `designation VARCHAR(100)`, add
  `status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'` (ACTIVE / SUSPENDED / REVOKED). `status`
  applies generically to any user row but is only ever changed via UI for `SCHOOL_MANAGEMENT`
  accounts; login is rejected for any non-ACTIVE user, which is a no-op for every existing
  account since they all default to ACTIVE.
- `management_permissions`: `id, user_id (FK users.id), permission_key VARCHAR(60),
  allowed BOOLEAN NOT NULL DEFAULT false`, unique `(user_id, permission_key)`. Keys:
  `MGMT_OVERVIEW, MGMT_STUDENTS, MGMT_STAFF, MGMT_ATTENDANCE, MGMT_SCHEDULE, MGMT_FINANCE,
  MGMT_EXAMINATIONS, MGMT_BOARD_RESULTS, MGMT_NOTIFICATIONS, MGMT_SUBSCRIPTION` (view, one per
  module), `REPORT_STUDENTS, REPORT_STAFF, REPORT_ATTENDANCE, REPORT_FINANCE,
  REPORT_EXAMINATIONS, REPORT_BOARD_RESULTS` (report-download, one per reportable module — the
  brief's "Student leave"/"Staff leave" reports fall under `REPORT_ATTENDANCE`, since leave
  records already live in attendance-service), and `SENSITIVE_DATA` (single flag, see
  Non-goals).
- `audit_log` (existing table, no schema change): new `action` values —
  `MANAGEMENT_ACCOUNT_CREATED/SUSPENDED/REACTIVATED/REVOKED`, `MANAGEMENT_PERMISSIONS_UPDATED`,
  `MANAGEMENT_REPORT_DOWNLOADED`, `MANAGEMENT_SENSITIVE_DATA_VIEWED`.

## Design

### Backend
- `Role` enum: add `SCHOOL_MANAGEMENT`. `RoleCheckConstraintRepairRunner`: add it to the CHECK
  list in the same change.
- New `ManagementAccessGuard` (auth-service): given the authenticated principal, confirms
  `role == SCHOOL_MANAGEMENT`, `status == ACTIVE`, and looks up one `permission_key` from
  `management_permissions`; throws 403 if missing. Every new management controller method
  calls it first, before touching any data. `schoolId` for every query comes from the JWT
  claim on the principal — never from a request parameter.
- Super Admin "Management Accounts" API (auth-service, `hasRole("SUPER_ADMIN")`):
  `POST /api/auth/management-accounts` (name, email, password, schoolId, designation,
  customDesignation), `GET /api/auth/management-accounts?schoolId=`, `PATCH
  .../{id}/status`, `PUT .../{id}` (edit name/email/designation — allowed regardless of
  current status, so a typo'd email on a REVOKED account can be corrected and reused rather
  than being permanently locked out of uniqueness), `PUT .../{id}/password` (Super Admin sets
  a new password directly — the only recovery path for a forgotten password, consistent with
  no invite-email flow existing), `GET`/`PUT .../{id}/permissions`, each writing one
  `audit_log` row. These are new, dedicated endpoints rather than reusing the existing
  `PUT /api/auth/users/{id}/password` (that one is scoped to a school's own ADMIN resetting
  their own staff's passwords, not to Super Admin managing a different account type).
- Management read API (`hasRole("SCHOOL_MANAGEMENT")`), one guarded controller per module,
  each a thin wrapper calling the existing service method: `GET /api/management/me` (profile +
  effective permissions, for building the nav), `GET /api/management/dashboard`, `GET
  /api/management/students`, `/staff`, `/attendance`, `/schedule`, `/finance`, `/examinations`,
  `/board-results`, `/notifications`, `/subscription`.
- Report Centre: `GET /api/management/reports/{reportType}?format=pdf|excel&...filters`.
  Checks the matching `REPORT_*` permission, pulls data from the existing service methods,
  renders via a new `PdfReportService` (new dependency — **OpenPDF**, confirmed default) or a
  new Excel builder following `FeeExcelService`'s existing pattern, logs
  `MANAGEMENT_REPORT_DOWNLOADED` with the report type, returns the file. Sensitive fields
  (contact info, per-student fee figures) are omitted/masked unless `SENSITIVE_DATA` is
  allowed, and that view is itself logged.

  The 12 reports named in the brief, each available as PDF and Excel, with the filters the
  brief calls for and the permission key that gates it:
  | Report | Filters | Permission |
  |---|---|---|
  | Student directory | class, section, academic year | `REPORT_STUDENTS` |
  | Class-wise student list | class, section | `REPORT_STUDENTS` |
  | Staff directory | — | `REPORT_STAFF` |
  | Student attendance | date range, class, section | `REPORT_ATTENDANCE` |
  | Staff attendance | date range | `REPORT_ATTENDANCE` |
  | Fee collection | date range, class | `REPORT_FINANCE` |
  | Outstanding fees | class | `REPORT_FINANCE` |
  | Payment history | date range, payment method | `REPORT_FINANCE` |
  | Examination results | academic year, class, exam | `REPORT_EXAMINATIONS` |
  | Board results | academic year | `REPORT_BOARD_RESULTS` |
  | Student leave | date range, class | `REPORT_ATTENDANCE` |
  | Staff leave | date range | `REPORT_ATTENDANCE` |
  Data for each comes from the same existing service methods the corresponding business-module
  page already uses (Phase 4) — Report Centre adds formatting/export on top, not new data
  access.

### Frontend
- `school-frontend/src/pages/superadmin/ManagementAccountsPage.jsx`: list (name, email,
  school, designation, status), "Add Management Account" form (school picker, designation
  dropdown + "Other" free text, name/email/password), a permissions panel per account
  (checkboxes for the 10 view + 6 report keys + 1 sensitive-data key), and
  activate/suspend/revoke actions. New Super Admin nav entry.
- `Role`→route plumbing: `Login.jsx` and `App.jsx`'s `HomeRedirect` get a `SCHOOL_MANAGEMENT`
  → `/management` branch; `ProtectedRoute` gets `SCHOOL_MANAGEMENT` in its role-aware redirect
  map. All additive — no existing branch changes.
- New `ManagementLayout.jsx`: on mount, calls `GET /api/management/me` once and builds its
  sidebar from the returned permissions (a module with `view=false` never renders a nav entry
  — this is UX only; the backend guard is the real enforcement).
- New, dedicated page per module under `school-frontend/src/pages/management/` — not the
  existing Admin page components. Each is read-only from the ground up: no Add/Edit/Delete
  button exists in the code, so there's nothing to hide. Each page reuses existing frontend
  service functions pointed at the new `/api/management/*` paths, with the same
  search/filter/pagination UI conventions already used on the Admin side.
- `ReportCentrePage.jsx`: per permitted report, a filter form (date range / class / section /
  academic year / payment method as relevant) and a Download PDF / Download Excel action that
  hits the report endpoint and saves the returned file.

## Testing
- Unit: `ManagementAccessGuard` denies a missing permission, denies a non-ACTIVE account,
  denies a non-`SCHOOL_MANAGEMENT` role.
- Integration: cross-school isolation (account for School A never sees School B data even if a
  request is crafted with School B's id); direct API calls to `/api/management/**` without a
  granted permission are rejected; every write-shaped verb (POST/PUT/PATCH/DELETE) against the
  management surface either doesn't exist as a route or 403s; sensitive fields are absent from
  both JSON responses and generated reports when `SENSITIVE_DATA` is off; audit rows are
  created for lifecycle/permission/report/sensitive-view actions.
- Regression: existing ADMIN/TEACHER/PARENT/SUPER_ADMIN flows pass unchanged — this is a pure
  addition, nothing existing is modified except the two files in Constraints.
- Manual, on local synthetic schools only (same rule as every other feature so far): full
  create-account → set permissions → log in as the management account → confirm nav matches
  permissions → pull one PDF and one Excel report → confirm a denied module 403s via direct
  URL and direct API call.

## Delivery phases
1. Role/schema foundation: `Role` enum + CHECK constraint, `users.status`/`designation`,
   `management_permissions` table. No visible behavior change yet.
2. Super Admin "Management Accounts": create/list/status/permissions APIs + audit logging +
   the Super Admin UI page.
3. Portal shell: login routing, `ManagementLayout`, `/api/management/me` +
   `/api/management/dashboard`, Overview page.
4. Business-module pages: Students, Staff, Attendance, Daily Schedule, Finance, Examinations,
   Board Results, Notifications, Subscription — one guarded endpoint + one page each.
5. Report Centre: OpenPDF + Excel generation for the 12 reports, report/sensitive-data
   enforcement, download auditing.
6. Security verification: the Testing section above, run for real, plus a full regression pass
   on existing roles.
7. Deploy decision — held for an explicit yes in chat, same as every other pending feature in
   this project right now.

## What's left to the builder
- Exact wording/labels in the UI (designation dropdown text, permission checkbox labels).
- Exact PDF layout/styling per report (OpenPDF gives raw drawing primitives — a builder should
  pick a simple, consistent table layout rather than this doc prescribing pixel positions).
- Whether `GET /api/management/me` or a lighter follow-up call also returns the school's name
  (needed for the portal header) — trivial either way.

## Calls I made (confirmed as correct defaults; restating for the record)
- No invite-email flow in v1; Super Admin sets the password directly.
- PDF via OpenPDF (new dependency); Excel via the existing Apache POI pattern.
- Audit logging reuses the existing `audit_log` table/service, not a new system.
- Single `SENSITIVE_DATA` flag rather than field-level permissions, for v1.
- New account-status column defaults every existing account to ACTIVE (no behavior change for
  them).
- Edit (name/email/designation) and password-reset are new, dedicated Super Admin endpoints
  (Design/Backend above) — the brief listed create/status/permissions but not these, and
  without them a typo or forgotten password would have no fix short of revoke-and-recreate.
- Revoking an account is terminal but does not delete the row or free its email automatically;
  if that email genuinely needs reuse, Super Admin edits it first (edit is allowed on a
  REVOKED account), which frees it for a new row.
