# School Management Portal — Foundation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Stand up the `SCHOOL_MANAGEMENT` role, its per-account permission model, Super Admin's
account-management screen, and a working portal shell — a management account can log in and
land on an Overview page whose navigation reflects exactly what it's been granted.

**Architecture:** Purely additive. New `management_permissions` table and two new `users`
columns in auth-service; a new `ManagementAccessGuard` that every new controller method calls
first; new Super-Admin-only account-management endpoints and a new SCHOOL_MANAGEMENT-only
`/api/management/me` + `/api/management/dashboard`; new frontend pages and three small,
additive edits to existing routing files. No existing controller, service method, or page is
modified.

**Tech Stack:** Spring Boot (Java 17, Maven, single `school-app` monolith), Spring Data
JPA/Hibernate (`ddl-auto: validate`), PostgreSQL, React + Vite, existing JWT auth
(`JwtAuthFilter`, `SecurityContextHolder`).

**Spec:** [docs/superpowers/specs/2026-12-04-school-management-portal-design.md](../specs/2026-12-04-school-management-portal-design.md)
(the plan argues from this spec — read both)

## Global Constraints
- **Every `@SpringBootTest` integration test lives under
  `school-management/school-app/src/test/java/...`** (keeping the same package name as the
  code under test — e.g. a test for `com.school.auth` code still declares `package
  com.school.auth;`, it just physically sits under `school-app`'s test tree) and runs via
  `mvn ... -pl school-app -am test -Dtest=...`. **Never** under the owning microservice
  module's own `src/test` tree (`auth-service/src/test/...`, run with `-pl auth-service`).
  Ruling made during Task 1 (see this plan's SDD ledger): `auth-service` has no
  `spring-boot-starter-test` dependency and no Spring Boot entry point of its own — `school-app`
  is the only module with a real `@SpringBootApplication` and the full module-scanning context.
  This codebase's only two existing full-context tests already follow exactly this pattern
  (`school-app/src/test/java/com/school/student/BulkUploadValidationTest.java` and
  `StudentPromotionValidationTest.java`, both testing `student-service` code). Every task
  below that names an `auth-service` test path/run command has already been corrected to this
  rule.
- Production runs Hibernate `ddl-auto: validate`. Every new column goes through
  `ModuleJpa.addColumnIfMissing(dataSource, table, column, type)`; every new table through
  `ModuleJpa.runIdempotentDdl(dataSource, sql)` — both called inside
  `AuthPersistenceConfig.authDataSource(...)`, same as the existing `schools.theme_color`
  example there.
- `RoleCheckConstraintRepairRunner`'s CHECK list and the `Role` enum change together, in the
  same task — never one without the other.
- `schoolId` for every `/api/management/**` query comes from the authenticated principal
  (`SecurityContextHolder` → email → `User.schoolId`), never from a request parameter.
- An absent row in `management_permissions` means **denied** — the reverse of the existing
  `FeatureToggle`/`SchoolModuleToggle` convention, which treats an absent row as enabled. Get
  this backwards and every new account starts with full access instead of none.
- No invite-email flow. Super Admin sets the initial password directly (same as Staff
  Accounts creation today).
- Build and run locally only, against synthetic test schools (local schemas 2–5, per the
  project's local-run notes — never schema 10 or any live data). Nothing in this plan is
  deployed; that is a separate, later approval.

## Review Focus
1. A SUSPENDED or REVOKED account must be rejected **at login** (401/403 from the login
   endpoint itself), not just hidden from a page later — Task 13's guard and Task 6's status
   endpoint both need a test proving the rejected login, not just a status flag changing.
2. A SCHOOL_MANAGEMENT account must get 403, not another school's data, when
   `/api/management/dashboard` or `/api/management/me` is called for a principal whose
   `schoolId` doesn't match a hand-crafted request — Task 13 needs an isolation test, not just
   a happy-path test.
3. An account with zero `management_permissions` rows must produce an empty-but-valid nav
   (`permissions: {}`), not a 500 — Task 13's `/api/management/me` needs this as an explicit
   test case, not just the "some permissions granted" case.
4. Editing a REVOKED account (Task 8) must succeed — status must never block the edit
   endpoint, only the login/guard path.
5. The CHECK constraint fix (Task 1) must be proven with a real `INSERT`-shaped test
   (`userRepository.save(...)` then flush), not just that the enum compiles — a constraint bug
   is invisible until something actually inserts that role value.

---

### Task 1: Add `SCHOOL_MANAGEMENT` to the `Role` enum and repair the DB CHECK constraint

**Files:**
- Modify: `school-management/school-common/src/main/java/com/school/common/enums/Role.java`
- Modify: `school-management/auth-service/src/main/java/com/school/auth/config/RoleCheckConstraintRepairRunner.java:36`
- Test: `school-management/school-app/src/test/java/com/school/auth/RoleCheckConstraintTest.java`

**Interfaces:**
- Produces: `Role.SCHOOL_MANAGEMENT` (enum constant), usable by every later task.

- [ ] **Step 1: Write the failing test**

```java
@SpringBootTest
class RoleCheckConstraintTest {
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;

    @Test
    void savesUserWithSchoolManagementRole() {
        School school = schoolRepository.save(School.builder().name("CheckConstraintTestSchool").build());
        User saved = userRepository.save(User.builder()
                .name("Mgmt Test").email("mgmt-check-test@example.com").password("x")
                .role(Role.SCHOOL_MANAGEMENT).schoolId(school.getId()).build());
        assertThat(userRepository.findById(saved.getId())).isPresent();
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -o -q -f school-management/pom.xml -pl school-app -am test -Dtest=RoleCheckConstraintTest`
Expected: FAIL — either a compile error (`SCHOOL_MANAGEMENT` doesn't exist yet) or, once the
enum alone is added, a `DataIntegrityViolationException` from the `users_role_check` constraint.

- [ ] **Step 3: Implement**

Add `SCHOOL_MANAGEMENT` as a fifth value to `Role.java`. In
`RoleCheckConstraintRepairRunner.java:36`, change the CHECK clause to
`CHECK (role IN ('SUPER_ADMIN','ADMIN','TEACHER','PARENT','SCHOOL_MANAGEMENT'))`.

- [ ] **Step 4: Run test to verify it passes**

Run: same command as Step 2. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add school-management/school-common/src/main/java/com/school/common/enums/Role.java \
        school-management/auth-service/src/main/java/com/school/auth/config/RoleCheckConstraintRepairRunner.java \
        school-management/school-app/src/test/java/com/school/auth/RoleCheckConstraintTest.java
git commit -m "feat: add SCHOOL_MANAGEMENT role"
```

---

### Task 2: Add `users.status` and `users.designation` columns

**Files:**
- Modify: `school-management/auth-service/src/main/java/com/school/auth/entity/User.java`
- Modify: `school-management/school-app/src/main/java/com/school/app/persistence/AuthPersistenceConfig.java:28`
- Test: `school-management/school-app/src/test/java/com/school/auth/UserStatusColumnTest.java`

**Interfaces:**
- Produces: `User.getStatus()`/`setStatus(String)` (values `"ACTIVE"`, `"SUSPENDED"`,
  `"REVOKED"` — a plain `String` field, not a JPA enum, so later tasks can compare/store
  without an extra converter), `User.getDesignation()`/`setDesignation(String)`.

- [ ] **Step 1: Write the failing test**

```java
@SpringBootTest
class UserStatusColumnTest {
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;

    @Test
    void newUserDefaultsToActiveStatusAndNullDesignation() {
        School school = schoolRepository.save(School.builder().name("StatusColTestSchool").build());
        User saved = userRepository.save(User.builder()
                .name("Status Test").email("status-col-test@example.com").password("x")
                .role(Role.TEACHER).schoolId(school.getId()).build());
        User reloaded = userRepository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo("ACTIVE");
        assertThat(reloaded.getDesignation()).isNull();
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -o -q -f school-management/pom.xml -pl school-app -am test -Dtest=UserStatusColumnTest`
Expected: FAIL (no `status`/`designation` field on `User` yet).

- [ ] **Step 3: Implement**

Add to `User.java`: `@Column(nullable = false) @Builder.Default private String status = "ACTIVE";`
and `@Column private String designation;`. In `AuthPersistenceConfig.authDataSource(...)`, add
(after the existing `theme_color` line):
```java
ModuleJpa.addColumnIfMissing(dataSource, "users", "status", "VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'");
ModuleJpa.addColumnIfMissing(dataSource, "users", "designation", "VARCHAR(100)");
```

- [ ] **Step 4: Run test to verify it passes**

Run: same command as Step 2. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add school-management/auth-service/src/main/java/com/school/auth/entity/User.java \
        school-management/school-app/src/main/java/com/school/app/persistence/AuthPersistenceConfig.java \
        school-management/school-app/src/test/java/com/school/auth/UserStatusColumnTest.java
git commit -m "feat: add account status and designation to users"
```

---

### Task 3: `management_permissions` table, entity, and repository

**Files:**
- Create: `school-management/auth-service/src/main/java/com/school/auth/entity/ManagementPermission.java`
- Create: `school-management/auth-service/src/main/java/com/school/auth/repository/ManagementPermissionRepository.java`
- Modify: `school-management/school-app/src/main/java/com/school/app/persistence/AuthPersistenceConfig.java`
- Test: `school-management/school-app/src/test/java/com/school/auth/ManagementPermissionRepositoryTest.java`

**Interfaces:**
- Produces: `ManagementPermission{id: Long, userId: Long, permissionKey: String, allowed: boolean}`;
  `ManagementPermissionRepository extends JpaRepository<ManagementPermission, Long>` with
  `Optional<ManagementPermission> findByUserIdAndPermissionKey(Long userId, String permissionKey)`
  and `List<ManagementPermission> findByUserId(Long userId)`. Task 4 and every later backend
  task consume these exact names.
- The permission keys that will be used (defined here as `public static final String`
  constants on `ManagementPermission` so every later task references the same literals, not
  re-typed strings): `MGMT_OVERVIEW, MGMT_STUDENTS, MGMT_STAFF, MGMT_ATTENDANCE, MGMT_SCHEDULE,
  MGMT_FINANCE, MGMT_EXAMINATIONS, MGMT_BOARD_RESULTS, MGMT_NOTIFICATIONS, MGMT_SUBSCRIPTION,
  REPORT_STUDENTS, REPORT_STAFF, REPORT_ATTENDANCE, REPORT_FINANCE, REPORT_EXAMINATIONS,
  REPORT_BOARD_RESULTS, SENSITIVE_DATA`.

- [ ] **Step 1: Write the failing test**

```java
@SpringBootTest
class ManagementPermissionRepositoryTest {
    @Autowired ManagementPermissionRepository permissionRepository;

    @Test
    void savesAndFindsByUserIdAndKey() {
        permissionRepository.save(ManagementPermission.builder()
                .userId(999L).permissionKey(ManagementPermission.MGMT_STUDENTS).allowed(true).build());
        assertThat(permissionRepository.findByUserIdAndPermissionKey(999L, ManagementPermission.MGMT_STUDENTS))
                .isPresent().get().extracting(ManagementPermission::isAllowed).isEqualTo(true);
        assertThat(permissionRepository.findByUserIdAndPermissionKey(999L, ManagementPermission.MGMT_STAFF))
                .isEmpty();
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -o -q -f school-management/pom.xml -pl school-app -am test -Dtest=ManagementPermissionRepositoryTest`
Expected: FAIL (class doesn't exist).

- [ ] **Step 3: Implement**

`ManagementPermission` entity: `@Entity @Table(name = "management_permissions",
uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "permission_key"}))`, fields
`id` (identity), `userId` (`@Column(name = "user_id")`), `permissionKey`
(`@Column(name = "permission_key")`), `allowed` (`boolean`, `@Column(nullable = false)`). Add
the 17 `permissionKey` string constants listed above. Repository: plain interface with the two
finder methods. In `AuthPersistenceConfig.authDataSource(...)`, add:
```java
ModuleJpa.runIdempotentDdl(dataSource, "CREATE TABLE IF NOT EXISTS management_permissions (" +
        "id BIGSERIAL PRIMARY KEY, user_id BIGINT NOT NULL, permission_key VARCHAR(60) NOT NULL, " +
        "allowed BOOLEAN NOT NULL DEFAULT false, " +
        "CONSTRAINT uq_mgmt_perm_user_key UNIQUE (user_id, permission_key))");
```

- [ ] **Step 4: Run test to verify it passes**

Run: same command as Step 2. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add school-management/auth-service/src/main/java/com/school/auth/entity/ManagementPermission.java \
        school-management/auth-service/src/main/java/com/school/auth/repository/ManagementPermissionRepository.java \
        school-management/school-app/src/main/java/com/school/app/persistence/AuthPersistenceConfig.java \
        school-management/school-app/src/test/java/com/school/auth/ManagementPermissionRepositoryTest.java
git commit -m "feat: add management_permissions table"
```

---

### Task 4: `ManagementAccessGuard`

**Files:**
- Create: `school-management/auth-service/src/main/java/com/school/auth/security/ManagementAccessGuard.java`
- Test: `school-management/school-app/src/test/java/com/school/auth/security/ManagementAccessGuardTest.java`

**Interfaces:**
- Consumes: `UserRepository.findByEmail(String)` (existing), `ManagementPermissionRepository`
  (Task 3), `SecurityContextHolder.getContext().getAuthentication().getName()` (existing
  pattern, see `UserService.currentActorEmail()`).
- Produces: `@Component class ManagementAccessGuard { User requireActiveManagementAccount();
  void requirePermission(String permissionKey); }`. `requireActiveManagementAccount()` throws
  `org.springframework.web.server.ResponseStatusException` with `HttpStatus.FORBIDDEN` unless
  the current principal's `User` row has `role == Role.SCHOOL_MANAGEMENT` and
  `status.equals("ACTIVE")`; on success it returns that `User` (so callers get `schoolId`
  without a second lookup). `requirePermission(key)` calls `requireActiveManagementAccount()`
  then throws the same 403 unless `ManagementPermissionRepository
  .findByUserIdAndPermissionKey(user.getId(), key)` is present and `allowed == true`. Every
  later management controller (Tasks 13, and all of Plans 2 and 3) calls one of these two
  methods first, before touching any data.

- [ ] **Step 1: Write the failing test**

```java
@SpringBootTest
class ManagementAccessGuardTest {
    @Autowired ManagementAccessGuard guard;
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;
    @Autowired ManagementPermissionRepository permissionRepository;

    private void loginAs(String email) {
        var auth = new UsernamePasswordAuthenticationToken(email, null, List.of());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @Test
    void rejectsNonManagementRole() {
        School school = schoolRepository.save(School.builder().name("GuardTestSchool").build());
        User teacher = userRepository.save(User.builder().name("T").email("guard-teacher@example.com")
                .password("x").role(Role.TEACHER).schoolId(school.getId()).build());
        loginAs(teacher.getEmail());
        assertThatThrownBy(guard::requireActiveManagementAccount)
                .isInstanceOf(ResponseStatusException.class)
                .hasFieldOrPropertyWithValue("statusCode", HttpStatus.FORBIDDEN);
    }

    @Test
    void rejectsSuspendedManagementAccount() {
        School school = schoolRepository.save(School.builder().name("GuardTestSchool2").build());
        User mgmt = userRepository.save(User.builder().name("M").email("guard-suspended@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("SUSPENDED").schoolId(school.getId()).build());
        loginAs(mgmt.getEmail());
        assertThatThrownBy(guard::requireActiveManagementAccount).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void requirePermissionRejectsWhenNoRowGranted() {
        School school = schoolRepository.save(School.builder().name("GuardTestSchool3").build());
        User mgmt = userRepository.save(User.builder().name("M2").email("guard-nogrant@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        loginAs(mgmt.getEmail());
        assertThatThrownBy(() -> guard.requirePermission(ManagementPermission.MGMT_STUDENTS))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void requirePermissionPassesWhenGranted() {
        School school = schoolRepository.save(School.builder().name("GuardTestSchool4").build());
        User mgmt = userRepository.save(User.builder().name("M3").email("guard-grant@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        permissionRepository.save(ManagementPermission.builder().userId(mgmt.getId())
                .permissionKey(ManagementPermission.MGMT_STUDENTS).allowed(true).build());
        loginAs(mgmt.getEmail());
        assertThatCode(() -> guard.requirePermission(ManagementPermission.MGMT_STUDENTS)).doesNotThrowAnyException();
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -o -q -f school-management/pom.xml -pl school-app -am test -Dtest=ManagementAccessGuardTest`
Expected: FAIL (class doesn't exist).

- [ ] **Step 3: Implement `ManagementAccessGuard`**

Resolve the current email the same way `UserService.currentActorEmail()` does
(`SecurityContextHolder.getContext().getAuthentication().getName()`); look up the `User` via
`userRepository.findByEmail(email)`; 403 if absent, if `role != SCHOOL_MANAGEMENT`, or if
`!"ACTIVE".equals(status)`.

- [ ] **Step 4: Run test to verify it passes**

Run: same command as Step 2. Expected: PASS (all 4 test methods).

- [ ] **Step 5: Commit**

```bash
git add school-management/auth-service/src/main/java/com/school/auth/security/ManagementAccessGuard.java \
        school-management/school-app/src/test/java/com/school/auth/security/ManagementAccessGuardTest.java
git commit -m "feat: add ManagementAccessGuard for SCHOOL_MANAGEMENT role/status/permission checks"
```

---

### Task 5: Super Admin — create a management account

**Files:**
- Create: `school-management/auth-service/src/main/java/com/school/auth/dto/CreateManagementAccountRequest.java`
- Create: `school-management/auth-service/src/main/java/com/school/auth/dto/ManagementAccountDTO.java`
- Create: `school-management/auth-service/src/main/java/com/school/auth/service/ManagementAccountService.java`
- Create: `school-management/auth-service/src/main/java/com/school/auth/controller/ManagementAccountController.java`
- Modify: `school-management/school-app/src/main/java/com/school/app/security/PerimeterSecurityConfig.java`
  (add `.requestMatchers("/api/auth/management-accounts/**").hasRole("SUPER_ADMIN")`)
- Test: `school-management/school-app/src/test/java/com/school/auth/ManagementAccountServiceTest.java`

**Interfaces:**
- Consumes: `UserRepository`, `PasswordEncoder`, `AuditLogRepository` (all existing, same as
  `UserService`'s constructor).
- Produces: `CreateManagementAccountRequest{name, email, password, schoolId, designation,
  customDesignation}`; `ManagementAccountDTO{id, name, email, schoolId, schoolName,
  designation, status, createdAt}`; `ManagementAccountService.create(CreateManagementAccountRequest)
  -> ManagementAccountDTO`. `POST /api/auth/management-accounts`. Later tasks (6–9) add sibling
  methods/endpoints to this same service/controller pair.

- [ ] **Step 1: Write the failing test**

```java
@SpringBootTest
class ManagementAccountServiceTest {
    @Autowired ManagementAccountService service;
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;
    @Autowired AuditLogRepository auditLogRepository;

    @Test
    void createsAccountWithHashedPasswordAndAuditEntry() {
        School school = schoolRepository.save(School.builder().name("CreateMgmtTestSchool").build());
        var request = new CreateManagementAccountRequest("Jane Owner", "jane-owner-test@example.com",
                "plaintextpw", school.getId(), "Owner", null);
        ManagementAccountDTO dto = service.create(request);
        User saved = userRepository.findByEmail("jane-owner-test@example.com").orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.SCHOOL_MANAGEMENT);
        assertThat(saved.getPassword()).isNotEqualTo("plaintextpw");
        assertThat(saved.getStatus()).isEqualTo("ACTIVE");
        assertThat(dto.getDesignation()).isEqualTo("Owner");
        assertThat(auditLogRepository.findAll()).anyMatch(a -> a.getAction().equals("MANAGEMENT_ACCOUNT_CREATED")
                && a.getTargetEmail().equals("jane-owner-test@example.com"));
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -o -q -f school-management/pom.xml -pl school-app -am test -Dtest=ManagementAccountServiceTest`
Expected: FAIL (classes don't exist).

- [ ] **Step 3: Implement**

`create(request)`: build a `User` with `role = SCHOOL_MANAGEMENT`, `status = "ACTIVE"`,
`password = passwordEncoder.encode(request.getPassword())`, `schoolId = request.getSchoolId()`,
`designation = "Other".equals(request.getDesignation()) ? request.getCustomDesignation() :
request.getDesignation()`; save; write one `AuditLogEntry` with `action =
"MANAGEMENT_ACCOUNT_CREATED"`, `targetEmail`, `targetRole = "SCHOOL_MANAGEMENT"`,
`schoolId = request.getSchoolId()` (same shape as `UserService.logAudit`, since this service
has no "acting admin's own school" to log — the actor is SUPER_ADMIN, so `schoolId` on the
audit row is the *target's* school, matching the existing nullable-for-SUPER_ADMIN-actions
convention). Controller: `@RestController @RequestMapping("/api/auth/management-accounts")`,
`POST` mapped to `create`.

- [ ] **Step 4: Run test to verify it passes**

Run: same command as Step 2. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add school-management/auth-service/src/main/java/com/school/auth/dto/CreateManagementAccountRequest.java \
        school-management/auth-service/src/main/java/com/school/auth/dto/ManagementAccountDTO.java \
        school-management/auth-service/src/main/java/com/school/auth/service/ManagementAccountService.java \
        school-management/auth-service/src/main/java/com/school/auth/controller/ManagementAccountController.java \
        school-management/school-app/src/main/java/com/school/app/security/PerimeterSecurityConfig.java \
        school-management/school-app/src/test/java/com/school/auth/ManagementAccountServiceTest.java
git commit -m "feat: Super Admin can create management accounts"
```

---

### Task 6: Super Admin — list management accounts and transition status

**Files:**
- Modify: `ManagementAccountService.java` (add `list(Long schoolId)` and
  `setStatus(Long id, String newStatus)`)
- Modify: `ManagementAccountController.java` (add `GET` and `PATCH .../{id}/status`)
- Test: append to `ManagementAccountServiceTest.java`

**Interfaces:**
- Produces: `ManagementAccountService.list(Long schoolIdOrNull) -> List<ManagementAccountDTO>`;
  `setStatus(Long id, String newStatus) -> ManagementAccountDTO` (`newStatus` one of `ACTIVE`,
  `SUSPENDED`, `REVOKED`; throws `BadRequestException` for any other value, mirroring the
  existing `BadRequestException` usage pattern in this package). `GET
  /api/auth/management-accounts?schoolId=`, `PATCH /api/auth/management-accounts/{id}/status`.

- [ ] **Step 1: Write the failing tests**

```java
@Test
void listsOnlyAccountsForRequestedSchool() {
    School schoolA = schoolRepository.save(School.builder().name("ListTestA").build());
    School schoolB = schoolRepository.save(School.builder().name("ListTestB").build());
    service.create(new CreateManagementAccountRequest("A1", "list-a1@example.com", "pw", schoolA.getId(), "Chairman", null));
    service.create(new CreateManagementAccountRequest("B1", "list-b1@example.com", "pw", schoolB.getId(), "Chairman", null));
    List<ManagementAccountDTO> result = service.list(schoolA.getId());
    assertThat(result).extracting(ManagementAccountDTO::getEmail).containsExactly("list-a1@example.com");
}

@Test
void suspendThenReactivateChangesStatus() {
    School school = schoolRepository.save(School.builder().name("StatusTransitionTestSchool").build());
    ManagementAccountDTO created = service.create(new CreateManagementAccountRequest(
            "S1", "status-transition@example.com", "pw", school.getId(), "Principal", null));
    assertThat(service.setStatus(created.getId(), "SUSPENDED").getStatus()).isEqualTo("SUSPENDED");
    assertThat(service.setStatus(created.getId(), "ACTIVE").getStatus()).isEqualTo("ACTIVE");
    assertThatThrownBy(() -> service.setStatus(created.getId(), "NOT_A_STATUS"))
            .isInstanceOf(BadRequestException.class);
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn -o -q -f school-management/pom.xml -pl school-app -am test -Dtest=ManagementAccountServiceTest`
Expected: FAIL (methods don't exist).

- [ ] **Step 3: Implement**

`list(schoolId)`: `schoolId == null ? userRepository.findByRole(Role.SCHOOL_MANAGEMENT) :
userRepository.findByRoleAndSchoolId(Role.SCHOOL_MANAGEMENT, schoolId)` (both finder methods
already exist on `UserRepository`, used elsewhere for `TEACHER`/`ADMIN`), mapped to DTOs.
`setStatus`: validate `newStatus` against the 3-value set, load the user, require
`role == SCHOOL_MANAGEMENT` (404/400 otherwise — this endpoint must not be able to touch a
different role's row), set status, save, write an `AuditLogEntry` with `action` one of
`MANAGEMENT_ACCOUNT_SUSPENDED/REACTIVATED/REVOKED` depending on the new value.

- [ ] **Step 4: Run tests to verify they pass**

Run: same command as Step 2. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add school-management/auth-service/src/main/java/com/school/auth/service/ManagementAccountService.java \
        school-management/auth-service/src/main/java/com/school/auth/controller/ManagementAccountController.java \
        school-management/school-app/src/test/java/com/school/auth/ManagementAccountServiceTest.java
git commit -m "feat: Super Admin can list and change status of management accounts"
```

---

### Task 7: Super Admin — edit account and reset password

**Files:**
- Modify: `ManagementAccountService.java` (add `update(Long id, UpdateManagementAccountRequest)`
  and `resetPassword(Long id, String newPassword)`)
- Create: `school-management/auth-service/src/main/java/com/school/auth/dto/UpdateManagementAccountRequest.java`
  (`name, email, designation, customDesignation`)
- Modify: `ManagementAccountController.java` (add `PUT .../{id}` and `PUT .../{id}/password`)
- Test: append to `ManagementAccountServiceTest.java`

**Interfaces:**
- Produces: `update(id, request) -> ManagementAccountDTO`, `resetPassword(id, newPassword) ->
  void`. Both work regardless of the account's current `status` (Review Focus item 4).

- [ ] **Step 1: Write the failing tests**

```java
@Test
void editSucceedsEvenWhenRevoked() {
    School school = schoolRepository.save(School.builder().name("EditRevokedTestSchool").build());
    ManagementAccountDTO created = service.create(new CreateManagementAccountRequest(
            "E1", "edit-revoked@example.com", "pw", school.getId(), "Headmaster", null));
    service.setStatus(created.getId(), "REVOKED");
    ManagementAccountDTO updated = service.update(created.getId(),
            new UpdateManagementAccountRequest("E1 Renamed", "edit-revoked-new@example.com", "Headmaster", null));
    assertThat(updated.getEmail()).isEqualTo("edit-revoked-new@example.com");
    assertThat(updated.getStatus()).isEqualTo("REVOKED");
}

@Test
void resetPasswordChangesHash() {
    School school = schoolRepository.save(School.builder().name("ResetPwTestSchool").build());
    ManagementAccountDTO created = service.create(new CreateManagementAccountRequest(
            "P1", "reset-pw@example.com", "oldpw", school.getId(), "Correspondent", null));
    String oldHash = userRepository.findByEmail("reset-pw@example.com").orElseThrow().getPassword();
    service.resetPassword(created.getId(), "newpw123");
    String newHash = userRepository.findByEmail("reset-pw@example.com").orElseThrow().getPassword();
    assertThat(newHash).isNotEqualTo(oldHash);
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn -o -q -f school-management/pom.xml -pl school-app -am test -Dtest=ManagementAccountServiceTest`
Expected: FAIL.

- [ ] **Step 3: Implement**

`update`: load by id, require `role == SCHOOL_MANAGEMENT`, set name/email/designation (same
"Other" resolution as Task 5), save, audit `MANAGEMENT_ACCOUNT_UPDATED` — no status check.
`resetPassword`: load by id, require `role == SCHOOL_MANAGEMENT`, set
`password = passwordEncoder.encode(newPassword)`, save, audit `MANAGEMENT_ACCOUNT_UPDATED`
with `details = "password reset"` — no status check.

- [ ] **Step 4: Run tests to verify they pass**

Run: same command as Step 2. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add school-management/auth-service/src/main/java/com/school/auth/dto/UpdateManagementAccountRequest.java \
        school-management/auth-service/src/main/java/com/school/auth/service/ManagementAccountService.java \
        school-management/auth-service/src/main/java/com/school/auth/controller/ManagementAccountController.java \
        school-management/school-app/src/test/java/com/school/auth/ManagementAccountServiceTest.java
git commit -m "feat: Super Admin can edit management accounts and reset their password"
```

---

### Task 8: Super Admin — get/set an account's permissions

**Files:**
- Create: `school-management/auth-service/src/main/java/com/school/auth/dto/ManagementPermissionDTO.java`
  (`permissionKey, allowed`)
- Modify: `ManagementAccountService.java` (add `getPermissions(Long userId) ->
  List<ManagementPermissionDTO>`, `setPermissions(Long userId, List<ManagementPermissionDTO>)`)
- Modify: `ManagementAccountController.java` (add `GET`/`PUT .../{id}/permissions`)
- Test: append to `ManagementAccountServiceTest.java`

**Interfaces:**
- Consumes: `ManagementPermissionRepository` (Task 3), its 17 key constants.
- Produces: `getPermissions(userId)` returns one `ManagementPermissionDTO` per one of the 17
  keys (`allowed = false` for any key with no stored row — never omit a key). `setPermissions`
  replaces the full set for that user in one call (delete-then-insert or upsert per key —
  implementer's choice, either is correct for this table's size).

- [ ] **Step 1: Write the failing test**

```java
@Test
void getPermissionsReturnsAllKeysDefaultingToFalse() {
    School school = schoolRepository.save(School.builder().name("PermGetTestSchool").build());
    ManagementAccountDTO created = service.create(new CreateManagementAccountRequest(
            "PermGet", "perm-get@example.com", "pw", school.getId(), "Owner", null));
    List<ManagementPermissionDTO> perms = service.getPermissions(created.getId());
    assertThat(perms).hasSize(17);
    assertThat(perms).allMatch(p -> !p.isAllowed());
}

@Test
void setPermissionsThenGetReflectsChange() {
    School school = schoolRepository.save(School.builder().name("PermSetTestSchool").build());
    ManagementAccountDTO created = service.create(new CreateManagementAccountRequest(
            "PermSet", "perm-set@example.com", "pw", school.getId(), "Owner", null));
    service.setPermissions(created.getId(), List.of(
            new ManagementPermissionDTO(ManagementPermission.MGMT_STUDENTS, true)));
    List<ManagementPermissionDTO> perms = service.getPermissions(created.getId());
    assertThat(perms).filteredOn(p -> p.getPermissionKey().equals(ManagementPermission.MGMT_STUDENTS))
            .extracting(ManagementPermissionDTO::isAllowed).containsExactly(true);
    assertThat(perms).filteredOn(p -> p.getPermissionKey().equals(ManagementPermission.MGMT_STAFF))
            .extracting(ManagementPermissionDTO::isAllowed).containsExactly(false);
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn -o -q -f school-management/pom.xml -pl school-app -am test -Dtest=ManagementAccountServiceTest`
Expected: FAIL.

- [ ] **Step 3: Implement**

`getPermissions`: for each of the 17 constants, look up
`permissionRepository.findByUserIdAndPermissionKey(userId, key)`, default `allowed = false` if
absent. `setPermissions`: for each entry in the incoming list, upsert (find-or-create by
`(userId, permissionKey)`, set `allowed`, save); audit one `MANAGEMENT_PERMISSIONS_UPDATED`
entry per call (not per key) with `details` summarizing what changed.

- [ ] **Step 4: Run tests to verify they pass**

Run: same command as Step 2. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add school-management/auth-service/src/main/java/com/school/auth/dto/ManagementPermissionDTO.java \
        school-management/auth-service/src/main/java/com/school/auth/service/ManagementAccountService.java \
        school-management/auth-service/src/main/java/com/school/auth/controller/ManagementAccountController.java \
        school-management/school-app/src/test/java/com/school/auth/ManagementAccountServiceTest.java
git commit -m "feat: Super Admin can read and update a management account's permissions"
```

---

### Task 9: Super Admin frontend — Management Accounts page (list, create, edit, status)

**Files:**
- Create: `school-frontend/src/services/managementAccountService.js`
- Create: `school-frontend/src/pages/superadmin/ManagementAccountsPage.jsx`
- Modify: the Super Admin sidebar/nav component (wherever `AddSchoolPage` or similar is linked
  — add a "Management Accounts" entry) and the Super Admin route tree in `App.jsx`

**Interfaces:**
- Consumes: `POST/GET/PUT/PATCH /api/auth/management-accounts*` (Tasks 5–7).
- Produces: a page reachable at `/super-admin/management-accounts`.

- [ ] **Step 1: Write `managementAccountService.js`**

Export `create`, `list(schoolId)`, `update(id, body)`, `setStatus(id, status)`,
`resetPassword(id, newPassword)` — thin wrappers over the existing `api` client, following the
exact pattern already used in `schoolService.js`/`authService.js` (same base-URL handling,
same `ApiResponse` unwrapping).

- [ ] **Step 2: Build `ManagementAccountsPage.jsx`**

A school picker (reuse `schoolService.listSchools()`), a table of accounts for the selected
school (name, email, designation, status, created date) with Suspend/Reactivate/Revoke buttons
per row (calling `setStatus`) and an Edit button (opens a form pre-filled via `update`), and an
"Add Management Account" form: name, email, password, designation dropdown (Correspondent /
Chairman / Owner / Principal / Headmaster / Other, with a free-text field appearing only for
Other), submitting via `create`. Follow the existing form/table/modal conventions already used
in `StaffAccountsPage.jsx` for visual consistency.

- [ ] **Step 3: Wire navigation**

Add the route and sidebar entry. No existing Super Admin route changes.

- [ ] **Step 4: Manual verification**

Start the local stack (per the project's run notes) and the frontend preview. Log in as Super
Admin on a synthetic school, create a management account, suspend it, reactivate it, edit its
email, confirm the table reflects each change without a full page reload where the existing
Staff Accounts page doesn't require one either.

- [ ] **Step 5: Commit**

```bash
git add school-frontend/src/services/managementAccountService.js \
        school-frontend/src/pages/superadmin/ManagementAccountsPage.jsx
git commit -m "feat: Super Admin Management Accounts page"
```

---

### Task 10: Super Admin frontend — permissions panel

**Files:**
- Modify: `school-frontend/src/services/managementAccountService.js` (add
  `getPermissions(id)`, `setPermissions(id, perms)`)
- Modify: `school-frontend/src/pages/superadmin/ManagementAccountsPage.jsx` (add a
  "Permissions" panel/modal per account)

**Interfaces:**
- Consumes: `GET`/`PUT /api/auth/management-accounts/{id}/permissions` (Task 8).

- [ ] **Step 1: Add the two service functions**, same wrapper pattern as Task 9.

- [ ] **Step 2: Build the permissions panel**

Three grouped checkbox lists against the 17 keys from Task 3 (module view — 10 keys; report
download — 6 keys; sensitive data — 1 key), labeled in plain language (e.g. `MGMT_STUDENTS` →
"Students", `REPORT_FINANCE` → "Finance reports", `SENSITIVE_DATA` → "Show unmasked contact
info and individual fee figures"). Loads via `getPermissions` when the panel opens, saves the
full set via `setPermissions` on submit.

- [ ] **Step 3: Manual verification**

Grant a couple of permissions for a test account, close and reopen the panel, confirm the
checkboxes reflect what was saved (proves the round-trip, not just the form rendering).

- [ ] **Step 4: Commit**

```bash
git add school-frontend/src/services/managementAccountService.js \
        school-frontend/src/pages/superadmin/ManagementAccountsPage.jsx
git commit -m "feat: Super Admin permissions panel for management accounts"
```

---

### Task 11: Login routing for `SCHOOL_MANAGEMENT`

**Files:**
- Modify: `school-frontend/src/pages/Login.jsx` (redirect branch)
- Modify: `school-frontend/src/App.jsx` (`HomeRedirect`, and a new protected `/management/*`
  route tree — the tree can mount a placeholder element for now; Task 14 fills it in)
- Modify: `school-frontend/src/components/common/ProtectedRoute.jsx` (role-aware redirect map)

**Interfaces:**
- Produces: a `SCHOOL_MANAGEMENT` user logging in lands on `/management`; a non-
  SCHOOL_MANAGEMENT user hitting `/management/*` is redirected to their own home, same as the
  existing behavior for the other three roles.

- [ ] **Step 1: Implement the three additive branches**

In each of the three files, add a `SCHOOL_MANAGEMENT` case/branch alongside the existing
`ADMIN`/`TEACHER`/`PARENT` ones, following each file's existing if/else or map shape exactly
(no existing branch's logic changes).

- [ ] **Step 2: Manual verification**

Using the dev-JWT-minting approach already used elsewhere in this project (sign a short-lived
token with `role=SCHOOL_MANAGEMENT`, put it in `localStorage`), confirm: visiting `/` redirects
to `/management`; visiting `/admin` as this role redirects away; visiting `/management` as an
ADMIN redirects away.

- [ ] **Step 3: Commit**

```bash
git add school-frontend/src/pages/Login.jsx school-frontend/src/App.jsx \
        school-frontend/src/components/common/ProtectedRoute.jsx
git commit -m "feat: route SCHOOL_MANAGEMENT accounts to the management portal"
```

---

### Task 12: `GET /api/management/me`

**Files:**
- Create: `school-management/auth-service/src/main/java/com/school/auth/dto/ManagementProfileDTO.java`
  (`name, designation, schoolId, schoolName, permissions: Map<String, Boolean>`)
- Create: `school-management/auth-service/src/main/java/com/school/auth/controller/ManagementPortalController.java`
- Modify: `PerimeterSecurityConfig.java` (`.requestMatchers("/api/management/**").hasRole("SCHOOL_MANAGEMENT")`)
- Test: `school-management/school-app/src/test/java/com/school/auth/ManagementPortalControllerTest.java`

**Interfaces:**
- Consumes: `ManagementAccessGuard.requireActiveManagementAccount()` (Task 4), `UserRepository`,
  `SchoolRepository`, `ManagementPermissionRepository`.
- Produces: `GET /api/management/me -> ManagementProfileDTO`, where `permissions` has exactly
  the 17 keys from Task 3, `true`/`false` each (Review Focus item 3 — never a partial map).

- [ ] **Step 1: Write the failing tests**

```java
@Test
void meReturnsAllPermissionKeysEvenWithNoneGranted() throws Exception {
    // create a SCHOOL_MANAGEMENT user with zero management_permissions rows, authenticate as
    // it (reuse the loginAs(email) helper pattern from ManagementAccessGuardTest), call the
    // endpoint via MockMvc, assert the JSON "permissions" object has exactly 17 keys, all false.
}

@Test
void meRejectsNonManagementRole() throws Exception {
    // authenticate as a TEACHER, call the endpoint, assert 403.
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn -o -q -f school-management/pom.xml -pl school-app -am test -Dtest=ManagementPortalControllerTest`
Expected: FAIL.

- [ ] **Step 3: Implement**

Controller method calls `guard.requireActiveManagementAccount()` first (this both enforces the
role/status check and returns the `User`), then loads the school name via
`schoolRepository.findById(user.getSchoolId())`, then builds the 17-key map the same way
Task 8's `getPermissions` does (reuse that method, or duplicate its loop — implementer's
choice, this table is small).

- [ ] **Step 4: Run tests to verify they pass**

Run: same command as Step 2. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add school-management/auth-service/src/main/java/com/school/auth/dto/ManagementProfileDTO.java \
        school-management/auth-service/src/main/java/com/school/auth/controller/ManagementPortalController.java \
        school-management/school-app/src/main/java/com/school/app/security/PerimeterSecurityConfig.java \
        school-management/school-app/src/test/java/com/school/auth/ManagementPortalControllerTest.java
git commit -m "feat: GET /api/management/me returns profile and effective permissions"
```

---

### Task 13: `GET /api/management/dashboard`

**Files:**
- Create: `school-management/auth-service/src/main/java/com/school/auth/dto/ManagementDashboardDTO.java`
  (`totalStudents, totalStaff, studentsOnLeaveToday, staffOnLeaveToday, upcomingExam,
  upcomingBirthdays` — each field present only when its gating permission is granted, `null`
  otherwise; the DTO documents which field needs which key in a one-line comment per field)
- Modify: `ManagementPortalController.java` (add `GET /dashboard`)
- Test: append to `ManagementPortalControllerTest.java`

**Interfaces:**
- Consumes: `ManagementAccessGuard` (Task 4); the existing cross-module service methods this
  monolith can now call directly in-process — `StudentService.searchStudents(null, null,
  "Active", null, Pageable.unpaged(), schoolId)` for the student count,
  `UserService.getStaffUsers()`-equivalent query scoped by the guard's resolved `schoolId` for
  staff count and birthdays (reuse the same birthday-computation logic
  `AdminDashboard.jsx` already has — port it to the backend here since this endpoint is new
  backend aggregation; do not call back into the frontend), `AttendanceService
  .getAllLeaveRecordsEnriched(schoolId)` + `getAllTeacherLeave(schoolId)` filtered to today's
  date for the two "on leave today" counts, `AcademicService.getAllExams(schoolId)` filtered to
  the nearest future date for `upcomingExam`.
- Produces: `GET /api/management/dashboard -> ManagementDashboardDTO`.

- [ ] **Step 1: Write the failing tests**

```java
@Test
void dashboardOmitsFieldsForUngrantedModules() throws Exception {
    // SCHOOL_MANAGEMENT user with zero permissions granted; call the endpoint; assert every
    // field in the JSON response is null (not absent, not a fabricated zero).
}

@Test
void dashboardPopulatesStudentCountWhenGranted() throws Exception {
    // grant MGMT_STUDENTS for the test account, seed one Active student for its school, call
    // the endpoint, assert totalStudents == 1.
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn -o -q -f school-management/pom.xml -pl school-app -am test -Dtest=ManagementPortalControllerTest`
Expected: FAIL.

- [ ] **Step 3: Implement**

Call `guard.requireActiveManagementAccount()` to get the `User` (and its `schoolId`); for each
dashboard field, check the matching permission via
`permissionRepository.findByUserIdAndPermissionKey(user.getId(), key)` before calling the
underlying service method — skip the call entirely (leave the field `null`) when not granted,
rather than fetching data you then discard.

- [ ] **Step 4: Run tests to verify they pass**

Run: same command as Step 2. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add school-management/auth-service/src/main/java/com/school/auth/dto/ManagementDashboardDTO.java \
        school-management/auth-service/src/main/java/com/school/auth/controller/ManagementPortalController.java \
        school-management/school-app/src/test/java/com/school/auth/ManagementPortalControllerTest.java
git commit -m "feat: GET /api/management/dashboard aggregate endpoint"
```

---

### Task 14: Frontend — `ManagementLayout` and Overview page

**Files:**
- Create: `school-frontend/src/services/managementPortalService.js` (`getMe()`,
  `getDashboard()`)
- Create: `school-frontend/src/layouts/ManagementLayout.jsx` (or alongside this project's
  existing layout location — match wherever `AdminLayout` lives)
- Create: `school-frontend/src/pages/management/ManagementOverviewPage.jsx`
- Modify: `school-frontend/src/App.jsx` (replace Task 11's placeholder `/management` element
  with the real layout + Overview route)

**Interfaces:**
- Consumes: `GET /api/management/me`, `GET /api/management/dashboard` (Tasks 12–13).

- [ ] **Step 1: Write the two service functions**, same wrapper pattern as elsewhere.

- [ ] **Step 2: Build `ManagementLayout.jsx`**

On mount, call `getMe()`. Render a sidebar with one entry per module whose matching
`MGMT_*` permission is `true` in the response (map each nav label to its module route and
permission key explicitly — a small lookup table, not a loop over raw strings the component
has to parse). Render the account's `designation` and `schoolName` in the header.

- [ ] **Step 3: Build `ManagementOverviewPage.jsx`**

Calls `getDashboard()`, renders a stat tile per non-null field, following this project's
existing stat-tile visual pattern (same component/class names `AdminDashboard.jsx` uses for its
tiles, for visual consistency). A field that's `null` (permission not granted) renders no
tile — not a tile with a placeholder.

- [ ] **Step 4: Manual verification**

Using the dev-JWT approach, create a SCHOOL_MANAGEMENT account via the Task 9 UI, grant it only
`MGMT_OVERVIEW` + `MGMT_STUDENTS` via the Task 10 panel, log in as it, confirm the sidebar shows
only Overview and Students, and the Overview page shows only the student-count tile.

- [ ] **Step 5: Commit**

```bash
git add school-frontend/src/services/managementPortalService.js \
        school-frontend/src/layouts/ManagementLayout.jsx \
        school-frontend/src/pages/management/ManagementOverviewPage.jsx \
        school-frontend/src/App.jsx
git commit -m "feat: management portal shell and Overview page"
```

---

## Self-Review Notes
- **Spec coverage:** Tasks 1–3 cover the design doc's Data Model section; 4 covers
  `ManagementAccessGuard`; 5–10 cover the Super Admin API/UI; 11–14 cover login routing and the
  portal shell/Overview. Phase 4 (the 9 business-module pages) and Phase 5 (Report Centre) are
  deliberately out of scope for this plan — see the two sibling plans
  (`2026-12-04-school-management-portal-modules.md`,
  `2026-12-04-school-management-portal-reports.md`); this plan's Task 14 leaves the layout in a
  state where adding a module page later is additive.
- **Review Focus:** all 5 items each map to an explicit test in the task that owns the
  behavior (items 1–3 → Tasks 4/12/13; item 4 → Task 7; item 5 → Task 1).
- **Type consistency:** the 17 permission-key constants are defined once (Task 3, on
  `ManagementPermission`) and referenced by name in every later task — no task re-types a
  literal string for a key.
