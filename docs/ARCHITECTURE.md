# EduCore School Management System: architecture

Written 2026-12-19 from the code at `a857872`. Read this before changing anything. It describes how the app
works today, the rules that keep it safe, and the move to Oracle Cloud. Server addresses, account ids and
credentials are deliberately not in this file.

## 1. The whole system

```
 Browser (admin, teacher, parent, management, super admin, owner)
    |
    |  static files                         |  JSON over HTTPS, header: Authorization: Bearer <JWT>
    v                                       v
 Vercel: React 18 + Vite           Caddy (TLS) -> one Docker container, one JVM (Java 17)
 school-frontend/                  school-management/school-app = Spring Boot modular monolith
                                            |
                                            |  six JDBC pools, one per module
                                            v
                                   PostgreSQL 18 (Neon today): six databases
                                   auth | student | academic | attendance | fee | notification
```

One deployment serves every school. A school is a row in `schools`; its data is separated by `school_id`.

## 2. Backend modules

| Maven module | Package | Owns (database) | API prefix |
|---|---|---|---|
| `school-common` | `com.school.common` | nothing; DTOs, `Role`, exceptions, module interfaces | none |
| `auth-service` | `com.school.auth` | `sms_auth_db`: users, schools, audit_log, feature_toggles, school_module_toggles, management_permissions, vacancies | `/api/auth/**`, `/api/management/me`, `/api/management/dashboard` |
| `student-service` | `com.school.student` | `sms_student_db`: students (photo is stored in the row) | `/api/students/**` |
| `academic-service` | `com.school.academic` | `sms_academic_db`: classes, subjects, section_subjects, exams, marks, homework, class_schedule, board_results + child tables | `/api/academic/**` |
| `attendance-service` | `com.school.attendance` | `sms_attendance_db`: attendance, holidays, leave_requests, teacher_leave_requests, leave_reasons | `/api/attendance/**` |
| `fee-service` | `com.school.fee` | `sms_fee_db`: fees, payments | `/api/fees/**` |
| `notification-service` | `com.school.notification` | `sms_notification_db`: notifications | `/api/notifications/**` |
| `school-app` | `com.school.app` | nothing of its own; the only runnable module | `/api/management/**` pages and reports, `/api/school/**` |

Rules:

1. A business module never depends on another business module. They talk through interfaces in
   `com.school.common.module` (`StudentModuleApi`, `AcademicModuleApi`, `AttendanceModuleApi`,
   `NotificationModuleApi`, `SchoolDataModule`, `UserDirectoryApi`), implemented by the owning module.
2. A feature that needs several modules lives in `school-app`, the only module that depends on all of them.
   `school-app` has **no Lombok**: write constructors and use Java records.
3. There is no `@Primary` DataSource, EntityManagerFactory or TransactionManager. Always name one:
   `@Qualifier("authDataSource")`, `@Transactional(transactionManager = "authTransactionManager")`.
   The other names follow the pattern `<module>DataSource`, `<module>TransactionManager`.
4. Several modules share simple class names, so beans use fully qualified names. Never look a bean up by short name.
5. Each module's `GlobalExceptionHandler` covers only its own package. Code in `com.school.app.*` has no handler:
   a `BadRequestException` thrown there becomes a 500 unless that package gets its own advice.
   `ResponseStatusException` works everywhere.
6. Every JSON answer is `ApiResponse { success, message, data, timestamp }`.

## 3. Database rules

- Hibernate runs with `ddl-auto: validate`. It never changes a schema; a missing column stops the boot.
- New column: `ModuleJpa.addColumnIfMissing(...)`. New table: `ModuleJpa.runIdempotentDdl(...)`. Both are called in
  the module's `*PersistenceConfig` data source method. Every statement must be repeatable and additive, so that the
  previous release still runs on the new schema.
- `users.role` has a CHECK constraint. `RoleCheckConstraintRepairRunner` rewrites it at each boot. A new role means
  changing the `Role` enum **and** that runner in the same commit.
- `audit_log.details` is VARCHAR(255). Cap anything of variable length.
- There are no cross-database joins. Read each database and combine in Java.
- Deleting a school removes its logins and toggles only. Its students, marks and fees stay behind with a `school_id`
  that no longer exists in `schools`.
- The startup `*Runner` classes run on every boot and must stay idempotent.

## 4. Roles and access

| Role | `school_id` | Home page | Can reach |
|---|---|---|---|
| `SUPER_ADMIN` | null | `/super-admin` | schools, subscriptions, global leave reasons, board results, management accounts |
| `ADMIN` | own school | `/admin` | everything of the own school, subject to module toggles |
| `TEACHER` | own school | `/teacher` | own class work, own schedule sessions |
| `PARENT` | own school | `/parent` | own child |
| `SCHOOL_MANAGEMENT` | own school | `/management` | read-only portal, per-account permissions |
| `BUSINESS_OWNER` | null | `/business` | `/api/business/**` only, no student data; accounts made by Super Admin at `/super-admin/owner-accounts` |

How a request is checked:

1. `SingleAuthorizationHeaderFilter` refuses more than one Authorization header.
2. `JwtAuthFilter` validates the token (HS256, 24 hours) and sets `ROLE_<role>`.
3. `PerimeterSecurityConfig` is default-deny. Public: POST login, parent-login, register; health and info.
   Rules are matched top to bottom, so a specific rule goes above a general one.
4. Most business controllers then read the token again with their own `JwtDecoder` and take `schoolId` from it.
   **A call with no Authorization header is treated as a trusted internal call**, so the perimeter must never
   let an anonymous request through to a business controller.
5. The catch-all rule admits any authenticated role except the confined ones. A new role with limited access must
   be added to that exclusion, otherwise it can call every business API.

A token lives 24 hours. Suspending an account only stops new logins, unless a guard re-reads the user on each
request, as `ManagementAccessGuard` does. Do the same for any new confined role.

`schoolId` always comes from the token or the user row, never from a parameter (only `SUPER_ADMIN` may pass one).

## 5. Frontend

- `src/App.jsx`: all routes. Pages are lazy chunks made with `lazyPage(loader, exportName)`; pages use named exports.
- `src/context/`: `AuthContext` (session in `localStorage` keys `token` and `user`), `ToastContext`
  (`addToast(message, type)`), `SchoolModulesContext` (per-school module toggles).
- `src/services/*.js`: one axios wrapper per area on top of `services/api.js`. They return the full envelope, so
  callers check `res.success && res.data`. A 401 signs the user out.
- `src/components/layout/`: `AppLayout` + `Sidebar` + `Navbar` for admin, teacher, parent and super admin.
  `ManagementLayout` is a separate shell. Every layout needs `<Suspense>` around `<Outlet/>`; without it the first
  click on a lazy page crashes the app.
- `src/index.css`: design tokens and shared classes (`stat-grid`, `stat-card`, `table-container`,
  `table-responsive`, `btn`, `badge`, `form-group`, `form-input`, `page-header`, `dash-grid`). No gradients.
  No entrance animation on page content: it traps modals under the top bar.
- A new role touches five places: `App.jsx` (`HomeRedirect` and routes), `ProtectedRoute.jsx`, `Login.jsx`,
  `AuthContext.jsx` (skip the school theme when the role has no school) and its layout.
- Charts use `recharts`, which is already installed. There is no frontend test runner; pure helpers are tested with
  `node --test`, pages are checked in a browser.

## 6. Things that surprise people

- The main project folder holds old unfinished edits. Work only in this worktree.
- Commit `07c1401` (Edit Class on Staff Accounts) is on this branch but was never put on the live website. A website
  release takes only the files of the new commits, on top of the live branch.
- The server clock is UTC. For "today" in business logic use `ZoneId.of("Asia/Kolkata")`.
- The database pool is tuned to let Neon sleep (`minimum-idle=0`). Do not add a timer that touches the database.
  There is no `@Scheduled` job in the app; do such work on the back of a real request.
- The JVM has a 320 MB heap and 20 request threads. Do not load whole tables or photos into memory.
- The runtime image is Java 17 while the PC has JDK 23. Compile with `-Dmaven.compiler.release=17`. OpenPDF stays
  at 2.0.6 for the same reason.
- `BulkUploadValidationTest.testClassSpecificTemplateGeneration` fails on this PC because of local sample data.
  It failed before this work and is not a regression.

## 7. Build, test, run

All integration tests live in `school-app/src/test/java` (package of the code under test). They need Docker's
`school-postgres` container and two environment variables. In Git Bash, from the worktree root:

```bash
docker start school-postgres
export JAVA_TOOL_OPTIONS='-Djdk.net.unixdomain.tmpdir=C:\Users\yousuf.suhail_cloud-\.tools\tmp'
export DB_PASSWORD=$(docker inspect school-postgres --format '{{range .Config.Env}}{{println .}}{{end}}' | sed -n 's/^POSTGRES_PASSWORD=//p')
export JWT_SECRET=$(cat /c/Users/yousuf.suhail_cloud-/.tools/school-local-jwt.secret)
MVN=/c/Users/yousuf.suhail_cloud-/.tools/apache-maven-3.9.16/bin/mvn.cmd

# chosen tests
$MVN -o -q -f school-management/pom.xml -pl school-app -am test -Dtest='NameOfTest' -Dsurefire.failIfNoSpecifiedTests=false -Dmaven.compiler.release=17
# the jar
$MVN -o -q -f school-management/pom.xml -pl school-app -am clean package -DskipTests -Dmaven.compiler.release=17
# the website
cd school-frontend && npx vite build
# website unit tests (money formatting, Oracle estimate)
cd school-frontend && npm test      # runs `node --test`; do not pass a directory (fails on Node 24)
```

Run the jar with the same variables (port 8080, health at `/actuator/health`). Never use
`school-management/.env` locally: it points at the live database.

## 8. Releases

1. Nothing is deployed until the user says "deploy". Nothing is pushed to the public repository without their OK.
2. Back up all six databases and take a "before" snapshot.
3. Backend first: upload the jar, build the image on the server from the current live image, swap with the health
   check and automatic rollback.
4. Website second, onto the live branch.
5. Take an "after" snapshot. The comparison must say `RESULT=NO_DATA_LOST`.
6. Check live: health 200, protected paths 401 without a token, no errors in the log, new bundle served.

The exact commands, names and addresses are in Claude's project memory (`school-management-live-deployment`,
`aws-account-move-2026-12`).

## 9. The move to Oracle Cloud

This is a separate project with its own approval. The target:

```
 Oracle Cloud, one Ampere A1 (ARM) server, Ubuntu, 2 OCPU / 12 GB, 50 GB+ disk
   Caddy (TLS) -> school-management container -> PostgreSQL 18 container (the same six databases)
   nightly pg_dump -> Object Storage, plus a copy off Oracle
 Website: stays on static hosting; only VITE_API_URL changes if the API address changes
```

Why the app can move without code changes:

- Everything is configured by environment variables: `*_DB_URL` (six), `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`,
  `CORS_ALLOWED_ORIGINS`, `PORT`, and the pool settings.
- The code is plain Java with no native library. Build the image for `linux/arm64`; `eclipse-temurin:17-jre` and
  `postgres:18` both have ARM images.
- Nothing calls an AWS API. **Keep it that way.** Cloud-specific values belong in data or environment variables.

What changes: the database is local, so the Neon sleep tuning and the keep-warm job are no longer needed, and
backups become our responsibility. Prove a restore before the switch. Order: build ARM image, restore a backup to
Oracle, compare the data, test with synthetic accounts, short write freeze, final dump and restore, compare again,
change DNS, keep the old server for one week.

Cost facts checked on 2026-12-19: Oracle publishes its price list in INR as open JSON. Two OCPU / 12 GB with 50 GB
disk is ₹2,826.31 for a 31-day month at full price and ₹0 inside the free allowance. Oracle reduced the Always Free
allowance to 2 OCPU / 12 GB in 2026, so a bigger server is not free.

## 10. Documents

| File | What it is |
|---|---|
| `docs/superpowers/specs/2026-12-19-owner-login-design.md` | Owner login: what it does and every calculation rule |
| `docs/superpowers/plans/2026-12-19-owner-login.md` | Owner login: build steps, in order |
| `docs/superpowers/specs/2026-12-04-school-management-portal-design.md` | The management portal, a good example of a confined role |
| `docs/modular-monolith-migration-plan.md` | Why the backend is one application with six databases |
