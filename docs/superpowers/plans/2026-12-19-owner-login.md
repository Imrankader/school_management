# Owner Login Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans (the user prefers native work, no
> subagents) to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A separate `BUSINESS_OWNER` login with five pages that show each school's use, price, cost share, and the
profit or loss of the whole business, with advice, on any hosting company.

**Architecture:** One new package, `com.school.app.business`, in `school-app`, because it reads all six databases. It
stores its data in new `business_*` tables through `JdbcTemplate` (no JPA entities). All money rules are pure classes
without Spring. A servlet filter counts use in memory and saves it on the back of requests.

**Tech Stack:** Java 17, Spring Boot, JdbcTemplate, PostgreSQL; React 18, Vite, recharts. No new dependency.

**Spec:** [2026-12-19-owner-login-design.md](../specs/2026-12-19-owner-login-design.md) (rules R1 to R12, advice table).
Read [ARCHITECTURE.md](../../ARCHITECTURE.md) first, sections 2, 3, 4, 6 and 7.

## Global Constraints

- Work only in this worktree, on branch `worktree-school-management-portal`. Commit locally. No push, no deploy, no
  connection to the live database. Never commit `.superpowers/`. Stage files by name, never `git add -A`.
- All tests go in `school-management/school-app/src/test/java/com/school/app/business/`. Commands are in
  ARCHITECTURE.md section 7. One `@SpringBootTest` class takes 30 to 60 seconds to start: run only the named classes
  while working, the full suite once in Task 11.
- `school-app` has no Lombok: records and explicit constructors.
- Always `@Qualifier("<module>DataSource")` and `@Transactional(transactionManager = "authTransactionManager")`.
- Dates: `ZoneId.of("Asia/Kolkata")`, through an injected `java.time.Clock` bean named `businessClock`.
- Money: `BigDecimal`, 10 decimals inside, `setScale(2, RoundingMode.HALF_UP)` in results. Never `double`.
- Schema statements are repeatable and only add things. No `@Scheduled`, no timer.
- The owner API never returns personal data of students, parents or staff. Never log a password or token.
- Screen text is plain English. Money on screen: `₹` with Indian grouping.
- End commit messages with the attribution line the session gives.

## Review Focus

1. Hosting moves in the middle of a month: old and new cost must be split by day, not both counted in full (Task 4).
2. A suspended owner with a token that is still valid gets 403 on the next request (Task 7).
3. The database fails while use is being saved: the school's request still succeeds and no count is lost (Task 5).
4. A school is deleted after it paid: its payments still count, and the pages still open (Task 7).
5. Nothing has been entered yet (no costs, no prices, no use): every page opens, shows 0 and says what to enter first,
   with no division by zero (Tasks 4 and 10).

## File Structure

```
school-common/.../module/LoginEvent.java                 record, published on each successful login
auth-service/.../service/OwnerAccountService.java        create, list, status, password
auth-service/.../controller/OwnerAccountController.java  /api/auth/owner-accounts
auth-service/.../dto/CreateOwnerAccountRequest.java, OwnerAccountDTO.java
school-app/src/main/java/com/school/app/business/
  BusinessSchema.java            the CREATE TABLE and seed statements
  BusinessConfig.java            businessClock bean
  model/                         records and enums (Task 3)
  store/BusinessStore.java       plans, contracts, payments, costs, bills, prices, settings
  store/UsageStore.java          usage, active users, storage snapshots
  calc/PlanPricing.java  RevenueCalculator.java  OracleCostCalculator.java  CostCalculator.java
       CostSharer.java  PriceSuggester.java  ProjectionCalculator.java  ProfitAdvisor.java
  usage/UsageRecorder.java  UsageTrackingFilter.java  LoginListener.java  StorageMeter.java
  oracle/OraclePriceClient.java
  SchoolFactsReader.java         schools + student counts + use, joined in Java
  BusinessService.java           puts stores and calculators together, checks input, writes the audit log
  BusinessAccessGuard.java  BusinessController.java  BusinessExceptionHandler.java
school-frontend/src/
  services/businessService.js  services/ownerAccountService.js  utils/money.js
  components/layout/BusinessLayout.jsx
  pages/business/OverviewPage.jsx SchoolsPage.jsx PaymentsPage.jsx CostsPage.jsx FuturePage.jsx
  pages/superadmin/OwnerAccountsPage.jsx
```

---

### Task 1: The role and its walls

**Files:**
- Modify: `school-common/.../enums/Role.java`, `auth-service/.../config/RoleCheckConstraintRepairRunner.java`,
  `auth-service/.../config/DefaultSchoolMigrationRunner.java`, `auth-service/.../service/UserService.java`,
  `school-app/.../security/PerimeterSecurityConfig.java`
- Test: `BusinessPerimeterTest.java` (`@SpringBootTest @AutoConfigureMockMvc`, filters ON; copy the token pattern from
  `PerimeterSecurityManagementConfinementTest`)

**Interfaces:**
- Produces: `Role.BUSINESS_OWNER`; `/api/business/**` needs that role; `/api/auth/owner-accounts/**` needs `SUPER_ADMIN`.

- [ ] **Step 1: Write the failing tests.** Users with `@example.com` emails, removed before and after each test.

```java
ownerIsRefusedOnEveryOtherApi():
  // for each of "/api/students", "/api/fees", "/api/attendance", "/api/academic/classes", "/api/notifications/my",
  // "/api/management/me", "/api/auth/schools", "/api/auth/staff", "/api/auth/feature-toggles", "/api/auth/owner-accounts"
  mockMvc.perform(get(path).header("Authorization", bearer(owner))).andExpect(status().isForbidden());
otherRolesAreRefusedOnBusinessApi():   // SUPER_ADMIN, ADMIN, TEACHER, PARENT, SCHOOL_MANAGEMENT
  mockMvc.perform(get("/api/business/me").header("Authorization", bearer(user))).andExpect(status().isForbidden());
businessApiWithoutTokenIs401();
adminCannotRegisterPrivilegedRoles():  // role = SUPER_ADMIN, SCHOOL_MANAGEMENT, BUSINESS_OWNER, sent with an ADMIN token
  mockMvc.perform(post("/api/auth/register")...).andExpect(status().isBadRequest());
  assertThat(userRepository.findByEmail("bo-escalate@example.com")).isEmpty();
adminCanStillRegisterATeacher();       // 201
ownerRowCanBeSaved();                  // proves the CHECK constraint
```

- [ ] **Step 2: Run** `-Dtest=BusinessPerimeterTest`. Expected: does not compile (`BUSINESS_OWNER` unknown).
- [ ] **Step 3: Implement.**
  - Add `BUSINESS_OWNER` to the enum and to the constraint's list.
  - `DefaultSchoolMigrationRunner`: also skip `BUSINESS_OWNER` when giving users a default school.
  - `UserService.register`: first line, unless the role is ADMIN, TEACHER or PARENT, throw
    `BadRequestException("This type of account cannot be created here.")`. The rest of the method stays as it is.
  - Perimeter: above the catch-all add `/api/business/**` → `hasRole("BUSINESS_OWNER")` and
    `/api/auth/owner-accounts/**` → `hasRole("SUPER_ADMIN")` (match the bare path too). Rename the catch-all helper to
    `authenticatedAndNotConfined` and exclude both `ROLE_SCHOOL_MANAGEMENT` and `ROLE_BUSINESS_OWNER`.
    `/api/auth/schools/me/theme` allows any authenticated user; leave it, it answers 400 for a user without a school.
- [ ] **Step 4: Run** `-Dtest='BusinessPerimeterTest,PerimeterSecurityManagementConfinementTest,RoleCheckConstraintTest'`.
  Expected: all pass. (`/api/business/me` has no controller yet; a 403 for the wrong role comes before the 404.)
- [ ] **Step 5: Commit** "Owner login: BUSINESS_OWNER role, confined to its own API".

### Task 2: Owner accounts for the Super Admin

**Files:** the four `auth-service` files above; test `OwnerAccountTest.java`.

**Interfaces:**
- Produces: `GET /api/auth/owner-accounts` → list of `{id, name, email, status}`; `POST` `{name, email, password}` → 201;
  `PATCH /{id}/status` `{status: "ACTIVE"|"SUSPENDED"}`; `PUT /{id}/password` `{newPassword}`.

- [ ] **Step 1: Write the failing tests:** `createListSuspendReactivateAndReset()`; `suspendedOwnerCannotLogIn()` (POST
  `/api/auth/login` → 400); `passwordShorterThanEightIsRefused()` on create and reset; `duplicateEmailIsRefused()`;
  `onlyOwnerAccountsCanBeTouchedHere()` (a teacher's id → 400); `theAnswerNeverContainsThePassword()`.
- [ ] **Step 2: Run** `-Dtest=OwnerAccountTest`. Expected: fails with 404.
- [ ] **Step 3: Implement**, following `ManagementAccountService` without school, designation and permissions. Save email
  trimmed. Audit actions: `OWNER_ACCOUNT_CREATED`, `_SUSPENDED`, `_REACTIVATED`, `_PASSWORD_RESET`, with `schoolId` null.
- [ ] **Step 4: Run again.** Expected: pass.
- [ ] **Step 5: Commit** "Owner login: Super Admin manages owner accounts".

### Task 3: Tables, records and stores

**Files:** `BusinessSchema.java`, `BusinessConfig.java`, `model/*`, `store/BusinessStore.java`, `store/UsageStore.java`;
modify `persistence/AuthPersistenceConfig.java`; tests `BusinessTestSupport.java`, `BusinessStoreTest.java`.

**Interfaces:**
- Produces: `public static List<String> BusinessSchema.statements()`; a `Clock businessClock` bean; these types:

```java
enum PaymentType { SUBSCRIPTION, SETUP, TRAINING, MIGRATION, OTHER }
enum CostCategory { SERVER, DATABASE, WEBSITE, DOMAIN, SUPPORT, OTHER }
enum CalcMode { MANUAL, ORACLE }   enum BillingCycle { MONTHLY, YEARLY, ONE_TIME }   enum Currency { INR, USD }
record Plan(Long id, String name, int minStudents, Integer maxStudents, BigDecimal annualPrice, BigDecimal extraPerStudent, BigDecimal setupFee)
record Contract(long schoolId, String schoolName, BigDecimal agreedAnnualPrice, BigDecimal setupFee, LocalDate startDate, LocalDate endDate, String note)
record Payment(Long id, long schoolId, String schoolName, BigDecimal amount, PaymentType type, LocalDate paidOn, String method, String note, String createdBy, LocalDateTime createdAt, LocalDateTime voidedAt, String voidReason)
record OracleSize(BigDecimal ocpus, BigDecimal memoryGb, BigDecimal diskGb, int vpu, boolean freeAllowance)
record Cost(Long id, String name, CostCategory category, String provider, CalcMode calcMode, BigDecimal amount, Currency currency, BillingCycle billingCycle, LocalDate startDate, LocalDate endDate, boolean coveredByCredits, OracleSize oracle, String note)
record Bill(long costId, YearMonth month, BigDecimal amount, Currency currency, String note)
record OraclePrices(BigDecimal ocpuHour, BigDecimal gbHour, BigDecimal diskGbMonth, BigDecimal perfUnitMonth, LocalDateTime fetchedAt)
record Settings(BigDecimal usdInrRate, BigDecimal targetMarginPercent, BigDecimal oracleFreeOcpuHours, BigDecimal oracleFreeGbHours, BigDecimal oracleFreeDiskGb, int schoolsPerServer, BigDecimal supportCostPerSchoolMonth)
record SchoolFacts(long id, String name, boolean active, String planType, LocalDate subscriptionEnd, int students, long requests, long logins, int activeUsers, long dataBytes)
```

  `BusinessStore` (constructor takes `@Qualifier("authDataSource") DataSource`): `List<Plan> plans()`,
  `void replacePlans(List<Plan>)`, `List<Contract> contracts()`, `void saveContract(Contract, String by)` (insert or update),
  `List<Payment> payments()`, `Payment addPayment(Payment)`, `boolean voidPayment(long id, String reason)`, `List<Cost> costs()`,
  `Cost saveCost(Cost)` (insert when id is null), `List<Bill> bills()`, `void saveBill(Bill)`, `void deleteBill(long, YearMonth)`,
  `OraclePrices oraclePrices()`, `void saveOraclePrices(OraclePrices)`, `Settings settings()`, `void saveSettings(Settings)`.
  `UsageStore`: `void add(List<UsageCount>, List<ActiveUser>)` in one transaction,
  `Map<Long, long[]> usage(YearMonth)` (requests, logins), `Map<Long, Integer> activeUsers(YearMonth)`,
  `Optional<LocalDate> countingSince()`, `void saveStorage(LocalDate, Map<Long, Long>, long totalBytes)`,
  `Map<Long, Long> storage(YearMonth)` (latest snapshot up to the month's end, else the earliest),
  `long totalDatabaseBytes()`, `boolean storageMeasuredOn(LocalDate)`; with
  `record UsageCount(long schoolId, LocalDate date, long requests, long logins)` and
  `record ActiveUser(YearMonth month, long schoolId, long userId)`.

- [ ] **Step 1: Write `BusinessTestSupport`**: a static `reset(DataSource auth)` that first asserts the JDBC URL contains
  `localhost` (throw otherwise), then empties all `business_*` tables and runs the seed statements again. Every Spring
  test of this feature calls it before and after each test.
- [ ] **Step 2: Write the failing tests** in `BusinessStoreTest`:

```java
seedsFourPlansOnce():            // run statements() twice
  assertThat(store.plans()).extracting(Plan::name).containsExactly("Small", "Medium", "Large", "Very Large");
  assertThat(store.plans().get(3).annualPrice()).isEqualByComparingTo("58000");
aSecondStartKeepsTheOwnersChanges():   // change Small to 20000 and usd_inr_rate to 95, run statements() again, both stay
seedSettingsAndPrices():         // usdInrRate 93, oracleFreeOcpuHours 1500, schoolsPerServer 50, ocpuHour 0.9298
contractIsInsertedThenUpdated();  voidedPaymentStaysInTheListWithItsReason();  oracleCostRoundTrip();  billReplacesTheSameMonth();
usageAddsUp():                   // add() 3 requests, then 4, for the same school and day → 7; the same active user twice → 1
nothingIsSavedWhenOneRowFails(): // add() with a second list that breaks a constraint → requests unchanged
```

- [ ] **Step 3: Run** `-Dtest=BusinessStoreTest`. Expected: does not compile.
- [ ] **Step 4: Implement.** Tables as in spec section 5, with `IF NOT EXISTS`, primary keys as listed, and an index on
  `business_payments(school_id)`. Seeds: settings and prices with `ON CONFLICT DO NOTHING`; plans with one
  `INSERT … SELECT … WHERE NOT EXISTS (SELECT 1 FROM business_plans)`. `fetched_at` of the seeded prices is
  `2026-12-19`. Usage rows use `ON CONFLICT … DO UPDATE SET requests = business_usage_daily.requests + EXCLUDED.requests`.
  Store the whole database size in `business_storage_daily` under `school_id` 0; `storage()` leaves that row out. In `AuthPersistenceConfig` run
  `BusinessSchema.statements()` through `ModuleJpa.runIdempotentDdl` after the existing statements.
- [ ] **Step 5: Run again.** Expected: pass.
- [ ] **Step 6: Commit** "Owner login: tables, starting values and stores".

### Task 4: The money rules

**Files:** `calc/*`; tests `PlanPricingTest`, `OracleCostCalculatorTest`, `CostCalculatorTest`, `RevenueCalculatorTest`,
`CostSharerTest`, `PriceSuggesterTest`, `ProjectionCalculatorTest`, `ProfitAdvisorTest`. Plain JUnit, no Spring.

**Interfaces:**
- Consumes: the records of Task 3.
- Produces (all static unless noted):

```java
BigDecimal PlanPricing.priceFor(List<Plan> plans, int students)                                                   // R1
BigDecimal OracleCostCalculator.cost(OracleSize s, int activeDays, int daysInMonth, OraclePrices p, Settings set)   // R5
record CostLine(Cost cost, BigDecimal amount, boolean realBill)
List<CostLine> CostCalculator.lines(List<Cost> costs, List<Bill> bills, YearMonth m, OraclePrices p, Settings set)  // R4, zero lines left out
BigDecimal RevenueCalculator.earned(Contract c, YearMonth m)          // subscription + setup part of R2
BigDecimal RevenueCalculator.otherIncome(List<Payment> ps, YearMonth m)   // TRAINING, MIGRATION, OTHER
BigDecimal RevenueCalculator.received(List<Payment> ps, YearMonth m)      // R3
BigDecimal RevenueCalculator.balance(Contract c, List<Payment> ofSchool, LocalDate today)   // R10
Map<Long, BigDecimal> CostSharer.share(List<CostLine> lines, List<SchoolFacts> activeSchools)   // R6
record Suggestion(BigDecimal price, boolean fromCosts)
Suggestion PriceSuggester.suggest(List<Plan> plans, int students, BigDecimal monthlyShare, Settings set)   // R9
BigDecimal ProjectionCalculator.averagePrice(List<Contract> current, List<Plan> plans)
Integer ProjectionCalculator.breakEven(List<CostLine> lines, BigDecimal averagePrice)          // R8, null when averagePrice is 0
record Projection(int schools, BigDecimal income, BigDecimal cost, BigDecimal profit)          // per year
Projection ProjectionCalculator.project(int schools, BigDecimal averagePrice, List<CostLine> lines, OraclePrices p, Settings set)   // R12
record Advice(String code, String severity, String text, String page)    // severity: danger, warning, info
List<Advice> ProfitAdvisor.advise(AdviceInput in)                        // spec section 7, same order and wording
record SchoolResult(SchoolFacts facts, Contract contract, BigDecimal monthlyShare, BigDecimal monthlyProfit, BigDecimal balance, Suggestion suggestion, String status)
record AdviceInput(YearMonth month, LocalDate today, List<CostLine> lines, BigDecimal profit, BigDecimal averagePrice, List<SchoolResult> schools, int deletedSchools, long deletedBytes, OraclePrices prices, Settings settings)
String Rupees.format(BigDecimal)    // 45360 → "₹45,360", 1234567.5 → "₹12,34,567.50", -500 → "-₹500"
```

- [ ] **Step 1: Write the failing tests.** Compare money with `isEqualByComparingTo`.

```java
// PlanPricing
0→18000  300→18000  301→32000  700→32000  701→58000  1200→58000  1201→58040  1500→70000
// Oracle: ocpus 2, memory 12, disk 50, vpu 10, seeded prices and settings
cost(full price, 31, 31) = 2826.31    cost(full price, 30, 30) = 2741.52    cost(free allowance, 31, 31) = 0.00
cost(4 / 24 / 250 with free allowance, 31, 31) = 2805.11
// CostCalculator
MONTHLY 2400 ending 2027-01-15, January → 1161.29
hostingMoveInTheMiddleOfAMonthIsNotCountedTwice(): MONTHLY 3100 ends 2027-01-15 and MONTHLY 3100 starts 2027-01-16 → sum 3100.00
USD 10 MONTHLY at rate 93 → 930.00    YEARLY 1200 → 100.00    ONE_TIME 500 only in the month of start_date
a real bill of 1000 replaces the estimate and realBill is true; a bill outside the active days still counts
// Revenue
earned(18000 a year, setup 3000, start 2027-01-01): January 4500.00, February 1500.00, December 2026 0.00
start 2027-01-17, January → 725.81 + 3000 = 3725.81
balance(18000, setup 3000, start 2026-01-10): on 2026-01-09 → 0; on 2026-01-10 → 21000; on 2027-01-10 → 39000;
  after a 5000 SUBSCRIPTION → 5000 less; a TRAINING or voided payment changes nothing
// CostSharer: sum of shares equals the sum of the lines, always
SERVER 100 for three schools with equal requests → 33.33, 33.33, 33.34 in some order
DATABASE 300 with data 1000 / 2000 / 0 bytes → 100, 200, 0
no requests at all → by students; no students either → equally; no schools → empty map
// PriceSuggester
share 350, margin 40, 161 students → 18000, fromCosts false
share 1500, margin 40, 161 students → 30000, fromCosts true
// Projection
breakEven(MONTHLY costs of 3780, average 18000) = 3; ONE_TIME costs are left out; average 0 → null; no costs → 0
project(60 schools, schoolsPerServer 50): a MANUAL SERVER cost doubles, a DOMAIN cost does not,
  an ORACLE cost of 2 / 12 / 50 with the allowance becomes 4 / 24 / 100, not 2 × 0
// ProfitAdvisor
nothingEnteredGivesNoCostsAdviceAndNoException();   lossSaysHowManySchools(): "₹3,780", "3 more schools", "₹18,000"
one test per code of the table, and creditsCostsAndOldDataComeLast()
```

- [ ] **Step 2: Run** the eight classes. Expected: does not compile.
- [ ] **Step 3: Implement.** For CostSharer, round each share to 2 decimals and add the difference to the largest one, per
  category. For R12, take recurring lines × 12 at a full month: recompute from `cost`, not from a prorated amount, but
  keep a real bill's amount when there is one.
- [ ] **Step 4: Run again.** Expected: pass. These tests need no database and take seconds.
- [ ] **Step 5: Commit** "Owner login: price, cost, share, forecast and advice rules".

### Task 5: Measuring use

**Files:** `LoginEvent.java`, `usage/*`; modify `AuthController.java` and `PerimeterSecurityConfig.java`; tests
`UsageRecorderTest` (no Spring, a fake store), `UsageTrackingTest` (Spring, filters on), `StorageMeterTest` (Spring).

**Interfaces:**
- Consumes: `UsageStore`, `JwtUtil`.
- Produces: `record LoginEvent(Long userId, Long schoolId)` in `com.school.common.module`;
  `UsageRecorder.request(long schoolId, long userId)`, `.login(long schoolId, long userId)`, `.flushNow()`;
  `StorageMeter.measureIfNeeded()`, `StorageMeter.measureNow()` → `record StorageResult(boolean complete, List<String> failed)`.

- [ ] **Step 1: Write the failing tests.**

```java
UsageRecorderTest:
  countsAreKeptWhenSavingFails():  // store throws once; request() does not throw; the next flushNow() saves all of them
  savesAtMostOnceEveryFiveMinutes();   // with a movable Clock
  aDayChangeInIndiaGoesToTheRightDay();  // 2026-12-19T18:29Z → 19 Dec, 18:31Z → 20 Dec
  thousandParallelRequestsCountAsThousand();
UsageTrackingTest:
  aTeacherRequestIsCountedForItsSchool();   // GET /api/notifications/my, then flushNow()
  superAdminOwnerAnonymousAndHealthCallsAreNotCounted();
  aLoginIsCountedOnceAndAWrongPasswordIsNot();
StorageMeterTest:
  aSchoolWithABiggerPhotoHasMoreBytes();    // two schools, students with a 1 KB and a 100 KB photo
  oneBrokenDatabaseStillGivesTheOthers();   // complete == false, failed == ["fee"]; pass in a data source that throws
```

- [ ] **Step 2: Run** the three classes. Expected: does not compile.
- [ ] **Step 3: Implement.**
  - `UsageRecorder`: `ConcurrentHashMap` counters; swap the map when saving; on failure add the counts back; a single
    daemon thread does the saving; `@PreDestroy` saves once more. It never throws to the caller. Between two saves hold
    each active user once.
  - `UsageTrackingFilter extends OncePerRequestFilter`, created inside `PerimeterSecurityConfig` and added after
    `UsernamePasswordAuthenticationFilter`. For a path starting with `/api/` with an authenticated user, read `schoolId`
    and `userId` from the token with `JwtUtil`; count only when `schoolId` is present. Wrap the counting in try/catch.
    Do not make it a `@Component`, or Boot registers it twice.
  - `AuthController`: publish `LoginEvent` after `login` and `parentLogin` succeed, when `schoolId` is not null.
    `LoginListener` uses `@EventListener` with try/catch.
  - `StorageMeter`: for each of the six data sources, read the tables and columns that have `school_id` from
    `information_schema.columns` (schema `public`, base tables only), build this statement per table with quoted names,
    and add the results per school. Query timeout 20 seconds. Skip `business_*` tables.

```sql
SELECT school_id, SUM(COALESCE(pg_column_size("col1"),0) + COALESCE(pg_column_size("col2"),0) + …)
FROM "table" WHERE school_id IS NOT NULL GROUP BY school_id
```

    (Tried on the local database: it reads the stored size without loading photos.) Total size:
    `SELECT pg_database_size(current_database())` per database.
- [ ] **Step 4: Run again**, together with `BusinessPerimeterTest`. Expected: pass.
- [ ] **Step 5: Commit** "Owner login: count requests, logins, active users and data size per school".

### Task 6: Oracle prices

**Files:** `oracle/OraclePriceClient.java`; test `OraclePriceClientTest` (a `com.sun.net.httpserver.HttpServer` on a free port).

**Interfaces:**
- Produces: `OraclePrices fetch()`, throws `OraclePriceException` with a sentence for the owner. Address from the property
  `business.oracle.price-url`, default `https://apexapps.oracle.com/pls/apex/cetools/api/v1/products/`.

- [ ] **Step 1: Write the failing tests** with real answers of the service as fixtures. Shape (checked 2026-12-19):

```json
{"items":[{"partNumber":"B93297","currencyCodeLocalizations":[{"currencyCode":"INR","prices":[
 {"model":"PAY_AS_YOU_GO","value":0,"rangeMin":0,"rangeMax":3000},
 {"model":"PAY_AS_YOU_GO","value":0.9298,"rangeMin":3000,"rangeMax":999999999999999}]}]}]}
```

  `readsTheHighestTierNotTheFreeOne()` → 0.9298, 0.13947, 2.37099, 0.158066; `aMissingPartIsAnError()`;
  `aZeroPriceIsAnError()`; `http500IsAnError()`; `aSlowAnswerStops()` (timeout made 200 ms in the test);
  `onlyThePartNumberAndCurrencyAreSent()`.
- [ ] **Step 2: Run**, expected: does not compile.
- [ ] **Step 3: Implement** with `java.net.http.HttpClient` and Jackson: one GET per part,
  `?partNumber={part}&currencyCode=INR`, 10-second timeout, `PAY_AS_YOU_GO` price with the highest `rangeMin`.
- [ ] **Step 4: Run again.** Expected: pass.
- [ ] **Step 5: Commit** "Owner login: read Oracle's public INR prices".

### Task 7: The owner API

**Files:** `SchoolFactsReader.java`, `BusinessService.java`, `BusinessAccessGuard.java`, `BusinessController.java`,
`BusinessExceptionHandler.java`; tests `BusinessApiTest`, `BusinessValidationTest` (Spring, real tokens, filters on).

**Interfaces:**
- Consumes: everything above.
- Produces, all under `/api/business`, all wrapped in `ApiResponse`, months as `yyyy-MM`:

| Method and path | Body → data |
|---|---|
| GET `/me` | → `{name, email}` |
| GET `/overview?month=` | → `{month, earned, received, cost, creditsCovered, profit, marginPercent, breakEvenSchools, averagePrice, activeSchools, payingSchools, hasCosts, costByCategory:[{category, amount}], trend:[{month, earned, cost, profit}] (12), year:{label, earned, received, cost, profit}, advice:[{code, severity, text, page}]}` |
| GET `/schools?month=` | → `{month, countingSince, totalDatabaseBytes, storageComplete, deletedSchools:{count, bytes}, schools:[{id, name, active, planType, subscriptionEnd, students, activeUsers, requests, logins, dataBytes, contract, planPrice, suggestedPrice, suggestedFromCosts, costShare, earned, profit, balance, status}]}` |
| PUT `/schools/{id}/contract` | `{agreedAnnualPrice, setupFee, startDate, endDate, note}` → contract |
| GET, POST `/payments` | `{schoolId, amount, type, paidOn, method, note}` → payment |
| POST `/payments/{id}/void` | `{reason}` → payment |
| GET, PUT `/plans` | `[{name, minStudents, maxStudents, annualPrice, extraPerStudent, setupFee}]` → plans |
| GET `/costs?month=` | → `{costs:[cost + monthAmount + realBill], bills, total, oraclePrices}` |
| POST `/costs`, PUT `/costs/{id}` | cost without id → cost |
| PUT, DELETE `/costs/{id}/bills/{month}` | `{amount, currency, note}` |
| POST `/costs/move-to-oracle` | `{date, ocpus, memoryGb, diskGb, vpu, freeAllowance, endCostIds}` → costs |
| POST `/oracle-prices/refresh` | → `{updated, message, prices}` |
| GET, PUT `/settings` | settings |
| GET `/projection?schools=10,25,50` | → `{averagePrice, schoolsPerServer, rows:[projection]}`; 1 to 10 numbers, each 1 to 10,000 |
| POST `/usage/measure` | → `{complete, failed}` |

- [ ] **Step 1: Write the failing tests** (`BusinessTestSupport.reset`; two test schools; other local schools exist, so
  check by school id or by sums, not by total counts).

```java
everythingOpensWhenNothingIsEntered():      // all GETs → 200; overview earned 0, cost 0, breakEvenSchools 0, advice contains NO_COSTS
aFullMonthAddsUp():                         // one contract 18000 from the first of the month, setup 0; MONTHLY cost 1000 →
                                            // earned 1500, cost 1000, profit 500, margin 33.33; the costShare values of all schools add up to 1000
suspendedOwnerIsLockedOutAtOnce():          // 200, then suspend, the same token → 403
paymentsOfADeletedSchoolStillCount():       // pay, delete the school row → received unchanged, /schools and /payments → 200
moveToOracleEndsOldCostsTheDayBefore();  moveToOracleChangesNothingWhenOneCostIdIsWrong():  // 404 and no Oracle cost saved
failedPriceRefreshKeepsOldPrices():         // updated false, prices unchanged, 200
noPersonalDataInAnyAnswer():                // a student "Zyx Private" with phone 9999912345: neither text is in any GET answer
auditRowsAreWrittenWithoutASchool();
// BusinessValidationTest, each 400 with a readable message
payment amount 0, -5, 100000000; unknown school → 404; end before start; plans with a gap, an overlap, not starting at 0,
two open-ended; void without a reason; void twice; second Oracle cost with the allowance in the same period;
month "2026-13"; projection "0", "abc" and 11 numbers; settings usdInrRate 0, margin 100; unreadable JSON
```

- [ ] **Step 2: Run** both classes. Expected: 404 or does not compile.
- [ ] **Step 3: Implement.**
  - `BusinessAccessGuard.requireOwner()` copies `ManagementAccessGuard.requireActiveManagementAccount()` for the new role.
    Every controller method calls it first.
  - `BusinessExceptionHandler`: `@RestControllerAdvice(basePackages = "com.school.app.business")`, same shape as the fee
    module's handler, plus `HttpMessageNotReadableException` and `MethodArgumentTypeMismatchException` → 400.
  - `SchoolFactsReader.read(YearMonth)`: schools from the auth database, student counts from the student database
    (`COALESCE(is_active, true)`), use and sizes from `UsageStore`.
  - `/overview` and `/schools` call `StorageMeter.measureIfNeeded()` first. The trend reads stores once and calculates
    12 months in memory, with no query per month.
  - A deleted school with a contract or payments appears in `/payments`, not in `/schools`. Its contract keeps earning
    until it has an end date; the Schools page offers "End contract" for it through the same PUT (allow the PUT when the
    school row is gone but a contract exists).
- [ ] **Step 4: Run again**, with `BusinessPerimeterTest`. Expected: pass.
- [ ] **Step 5: Commit** "Owner login: the business API".

### Task 8: Frontend shell, sign-in and Owner Accounts

**Files:** `money.js`, `money.test.mjs` (in `school-frontend/tests/`), `businessService.js`, `ownerAccountService.js`,
`BusinessLayout.jsx`, `OwnerAccountsPage.jsx`; modify `App.jsx`, `ProtectedRoute.jsx`, `Login.jsx`, `AuthContext.jsx`,
`Sidebar.jsx`.

**Interfaces:**
- Produces: `rupees(n)`, `bytes(n)`, `monthLabel("2026-12")` → "December 2026", `currentMonth()` (India time); routes
  `/business`, `/business/schools`, `/business/payments`, `/business/costs`, `/business/future`, `/super-admin/owner-accounts`;
  the chosen month is kept in the URL as `?month=`.

- [ ] **Step 1: Write `money.test.mjs`:** `rupees(45360)` "₹45,360"; `rupees(1234567.5)` "₹12,34,567.50"; `rupees(-500)`
  "-₹500"; `rupees(null)` "–"; `bytes(0)` "0 KB"; `bytes(1536)` "1.5 KB"; `bytes(52428800)` "50 MB". Run
  `node --test school-frontend/tests/`. Expected: fails. Implement. Expected: passes.
- [ ] **Step 2: Wire the role** in the five places of ARCHITECTURE.md section 5. `AuthContext`: skip the theme request for
  `BUSINESS_OWNER` the same way as for `SUPER_ADMIN`. `ProtectedRoute`: add `SUPER_ADMIN` → `/super-admin` too; today it
  sends that role to the login page.
- [ ] **Step 3: `BusinessLayout`**: look of `ManagementLayout`, phone menu of `AppLayout` (`sidebarOpen`, overlay,
  `mobile-menu-btn`), title "EduCore Business", `<Suspense>` around `<Outlet/>`. Do not use `Breadcrumb`: its home link
  goes to `/admin`.
- [ ] **Step 4: `OwnerAccountsPage`**: table, add, suspend or reactivate, reset password. Text under the title: "Owner
  accounts see prices, costs and profit. They cannot see student data." Sidebar entry after Management Accounts.
- [ ] **Step 5: Build** with `npx vite build`. Expected: no errors. The five pages may be a heading for now.
- [ ] **Step 6: Commit** "Owner login: sign-in, menu and Owner Accounts page".

### Task 9: Overview and Schools pages

**Files:** `OverviewPage.jsx`, `SchoolsPage.jsx`.

- [ ] **Step 1: `OverviewPage`** as drawn in spec section 4. Four cards: Earned (below it "Received ₹x"), Cost (below it
  "₹x covered by credits" when above 0), Profit or Loss (the label changes, red below 0), Schools to break even ("You
  have n paying schools"). Chart: recharts bars for earned and cost and a line for profit, with legend, tooltip in
  rupees, and the same numbers in a table behind "Show numbers". Colours: `--primary`, `--warning`, `--success`. An advice
  item shows its text and a button "Open {page}". Category shares use a table with percentages. While loading show a
  skeleton; on error a message with "Try again".
- [ ] **Step 2: `SchoolsPage`**: columns School, Students, Active users, Requests, Data, Agreed price, Suggested price, Cost
  share, Profit, Balance, Status. Status text: "No price yet", "Profit", "Loss". Search by name. "Set price" dialog: the
  suggested price is shown with its reason ("from your price list" or "from your costs") and filled in only when the
  owner clicks "Use this". Under the table: "Cost share is an estimate. All schools use the same server, so it is
  divided by how much each school uses." Then "Counting since {date}" or "Counting starts when the first school uses
  the app.", the total database size, deleted schools' data, and "Measure again".
- [ ] **Step 3: Build, then check in the browser** (how: Task 11, step 2). Expected: both pages open with and without data.
- [ ] **Step 4: Commit** "Owner login: Overview and Schools pages".

### Task 10: Payments, Costs and Future pages

**Files:** `PaymentsPage.jsx`, `CostsPage.jsx`, `FuturePage.jsx`.

- [ ] **Step 1: `PaymentsPage`**: totals (received this month, this financial year, still to be paid), add form, list with
  school and date filter, "Void" with a required reason. Voided rows stay, greyed, with the reason.
- [ ] **Step 2: `CostsPage`**: month picker; cost table with the amount of the month marked "estimate" or "real bill"; add and
  edit (the Oracle fields appear only for calculation "Oracle price list"); "Enter real bill"; "Move to Oracle" with
  2 OCPU / 12 GB / 50 GB / 10 filled in, the costs to end as checkboxes, and a before and after amount; Oracle price card
  with the date and "Refresh prices"; price list table; settings. Empty state: "Add what you pay for the server, the
  database and the domain. The profit is only real when all costs are here."
- [ ] **Step 3: `FuturePage`**: table for 10, 25 and 50 schools and one own number: income, cost, profit per year, plus a
  bar chart. Beside it the assumptions: average price, schools per server ("your assumption, not measured"), support
  cost per school, with a link to the settings. Title: "Estimate, not a promise".
- [ ] **Step 4: Check all three in the browser with an empty database and with data.** Expected: no "NaN", "undefined" or
  "Infinity" anywhere; the API's message is shown when input is refused.
- [ ] **Step 5: Commit** "Owner login: Payments, Costs and Future pages".

### Task 11: Prove it

- [ ] **Step 1: Full backend suite** (`-Dtest` left out). Expected: everything passes except
  `BulkUploadValidationTest.testClassSpecificTemplateGeneration`, which failed before this work.
- [ ] **Step 2: Walk through the real app.** Build the jar and run it on port 8080 against the local database (variables in
  ARCHITECTURE.md section 7, as a background task). Start the website with the `school-frontend-worktree` entry. If the
  preview starts from the main folder, stop: the main folder has other code. Sample schools only. Create the first owner
  through the Super Admin page, with a Super Admin token signed with the local secret. Check:
  - sign in as the owner with the real login form, open all five pages from the menu, reload on each;
  - set two prices, add three payments, void one, add AWS and database costs, enter a bill, move to Oracle mid-month,
    refresh prices; compare Overview with the sums done by hand;
  - sign in as admin, teacher and parent: nothing changed for them, and `/business` sends them to their own page;
  - the owner opening `/admin` lands on `/business`;
  - 375 px width: menu opens and closes, no page scrolls sideways;
  - no errors in the browser console or in the application log.
- [ ] **Step 3: Start the previous release on the new schema.** Remove local owner rows, run the jar built from `a857872`
  (`git worktree add --detach <scratchpad>/wt-old a857872`) and see it become healthy. This proves the rollback.
- [ ] **Step 4: Clean up:** stop what you started, remove sample rows, the temporary worktree and any temporary launch entry.
- [ ] **Step 5: Update** `docs/ARCHITECTURE.md` (the role is no longer "planned") and Claude's project memory. Commit.
- [ ] **Step 6: Report** what was checked, and ask whether to deploy. Do not deploy.

---

## Release: only after the user says "deploy"

Follow ARCHITECTURE.md section 8 and the deployment notes in project memory. Extra points for this feature:

1. The rollback image is the one that is live now. The new tables show up in the data comparison as "new table"; that is
   expected. Changed or missing rows in old tables are not.
2. Website: put only the frontend files of these commits on the live branch. `07c1401` (Edit Class) is still held back;
   `Sidebar.jsx`, `App.jsx` and `AuthContext.jsx` must not bring it along.
3. Check live: `/api/business/me` without a token is 401. Use no real school account for tests.
4. Create the first owner account only after the release is confirmed healthy. The user types the password.
5. The user enters the costs. Figures to start from: the AWS server, covered by credits, about 24 USD a month (an
   estimate from 2026-12-10), and the Neon database, 16.6 USD in November 2026 (measured use × list price). Ask them to
   replace both with the real bills.
