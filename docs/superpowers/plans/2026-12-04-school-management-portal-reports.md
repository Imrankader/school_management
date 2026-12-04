# School Management Portal — Report Centre Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add the Report Centre — the 12 reports the brief names, each downloadable as PDF and
Excel, permission-gated, sensitive-data-masked by default, and audit-logged.

**Architecture:** Two small, generic renderers (`PdfReportService` using a new OpenPDF
dependency, `ExcelReportService` following the existing Apache POI pattern already used by
`FeeExcelService`) that turn `(headers, rows)` into bytes; one controller,
`ManagementReportController`, placed in `school-app` (the aggregator module, same home as the
existing cross-cutting `SchoolDataController`) that maps each of the 12 report types to the
module service method that already supplies its data (the same methods the business-module
plan's pages call), builds rows, masks sensitive columns when `SENSITIVE_DATA` isn't granted,
and logs the download.

**Tech Stack:** Same as the foundation plan, plus a new dependency: OpenPDF
(`com.github.librepdf:openpdf`) — confirm the current stable version on first implementation
rather than trusting a version number written months earlier.

**Spec:** [docs/superpowers/specs/2026-12-04-school-management-portal-design.md](../specs/2026-12-04-school-management-portal-design.md)

**Prerequisite:** both `2026-12-04-school-management-portal-foundation.md` and
`2026-12-04-school-management-portal-modules.md` complete — this plan reuses the same service
methods Plan 2's pages already call, plus `ManagementAccessGuard` and the 17 permission keys
from Plan 1.

## Global Constraints
- `ManagementReportController`'s single endpoint calls `guard.requirePermission(...)` with the
  report's matching `REPORT_*` key before touching any data — the same rule as every controller
  in the previous two plans.
- Sensitive columns (contact info; per-row, non-aggregate monetary figures) are masked unless
  `SENSITIVE_DATA` is also granted — masking is columns going blank/omitted, never the whole
  report being denied (a report permission and the sensitive-data permission are independent,
  per the design doc).
- Every successful download writes one `MANAGEMENT_REPORT_DOWNLOADED` audit row; a download
  that actually included unmasked sensitive columns additionally writes one
  `MANAGEMENT_SENSITIVE_DATA_VIEWED` row.
- No report endpoint accepts a `schoolId` parameter from the request.

## Review Focus
1. A report requested with `SENSITIVE_DATA` not granted must have its sensitive columns
   genuinely absent from the output bytes (checked by parsing the generated file in the test),
   not merely blank-looking in a column the data is still embedded near.
2. `REPORT_FINANCE` must gate all three finance reports (Fee collection, Outstanding fees,
   Payment history) — a test requesting one of the three with only another's permission
   granted must 403, proving the key isn't accidentally scoped to just one report.
3. The `format=` parameter must reject anything other than `pdf`/`excel` with a 400, not
   silently default to one or the other.
4. `MANAGEMENT_SENSITIVE_DATA_VIEWED` must NOT be logged for a report that has no sensitive
   columns at all (e.g. Board results) even when the requester's `SENSITIVE_DATA` flag happens
   to be true — the audit trail should reflect what was actually exposed, not what was merely
   permitted.
5. Every one of the 12 `reportType` values must be reachable and produce non-empty output for
   a school with at least one row of underlying data — a typo'd mapping for one report type is
   easy to miss if tests only cover a couple of the twelve.

---

### Task 1: Generic PDF renderer

**Files:**
- Modify: `school-management/school-app/pom.xml` (add the OpenPDF dependency, in whichever
  section/parent this project already declares Apache POI's version — follow that existing
  convention)
- Create: `school-management/school-app/src/main/java/com/school/app/management/PdfReportService.java`
- Test: `school-management/school-app/src/test/java/com/school/app/management/PdfReportServiceTest.java`

**Interfaces:**
- Produces: `PdfReportService.render(String title, List<String> columnHeaders,
  List<List<String>> rows) -> byte[]` (one PDF, one table, a title line above it — no other
  layout requirement). Every report task below builds its `(headers, rows)` from existing DTOs
  and calls this.

- [ ] **Step 1: Write the failing test**

```java
@Test
void rendersNonEmptyPdfWithGivenRowCount() throws Exception {
    byte[] pdf = pdfReportService.render("Test Report",
            List.of("Name", "Class"), List.of(List.of("Asha", "5"), List.of("Ravi", "6")));
    assertThat(pdf).isNotEmpty();
    // parse back with PDFBox's PDFTextStripper (test-scope dependency) or OpenPDF's own
    // PdfReader, and assert the extracted text contains "Asha" and "Ravi" — proves real content,
    // not just a non-empty byte array.
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -o -q -f school-management/pom.xml -pl school-app -am test -Dtest=PdfReportServiceTest`
Expected: FAIL (class doesn't exist).

- [ ] **Step 3: Implement**

Standard OpenPDF usage: a `Document`/`PdfWriter` to a `ByteArrayOutputStream`, a `Paragraph`
for the title, a `PdfPTable` with `columnHeaders.size()` columns, one header row, one row per
entry in `rows`.

- [ ] **Step 4: Run test to verify it passes**

Run: same command as Step 2. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add school-management/school-app/pom.xml \
        school-management/school-app/src/main/java/com/school/app/management/PdfReportService.java \
        school-management/school-app/src/test/java/com/school/app/management/PdfReportServiceTest.java
git commit -m "feat: generic PDF table renderer for Report Centre"
```

---

### Task 2: Generic Excel renderer

**Files:**
- Create: `school-management/school-app/src/main/java/com/school/app/management/ExcelReportService.java`
- Test: `school-management/school-app/src/test/java/com/school/app/management/ExcelReportServiceTest.java`

**Interfaces:**
- Produces: `ExcelReportService.render(String sheetName, List<String> columnHeaders,
  List<List<String>> rows) -> byte[]`, same contract as Task 1's PDF renderer.

- [ ] **Step 1: Write the failing test**

```java
@Test
void rendersWorkbookWithGivenRowCount() throws Exception {
    byte[] xlsx = excelReportService.render("Test Report",
            List.of("Name", "Class"), List.of(List.of("Asha", "5"), List.of("Ravi", "6")));
    try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
        var sheet = workbook.getSheetAt(0);
        assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Name");
        assertThat(sheet.getRow(1).getCell(0).getStringCellValue()).isEqualTo("Asha");
        assertThat(sheet.getLastRowNum()).isEqualTo(2);
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -o -q -f school-management/pom.xml -pl school-app -am test -Dtest=ExcelReportServiceTest`
Expected: FAIL.

- [ ] **Step 3: Implement**

Follow `FeeExcelService`'s existing `XSSFWorkbook` setup/header-row/data-row pattern exactly,
generalized to take `columnHeaders`/`rows` instead of this service's specific fee columns.

- [ ] **Step 4: Run test to verify it passes**

Run: same command as Step 2. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add school-management/school-app/src/main/java/com/school/app/management/ExcelReportService.java \
        school-management/school-app/src/test/java/com/school/app/management/ExcelReportServiceTest.java
git commit -m "feat: generic Excel table renderer for Report Centre"
```

---

### Task 3: `ManagementReportController` — wire all 12 reports

**Files:**
- Create: `school-management/school-app/src/main/java/com/school/app/management/ManagementReportController.java`
- Create: `school-management/school-app/src/main/java/com/school/app/management/ReportType.java`
  (enum with the 12 values below)
- Modify: `school-management/school-app/src/main/java/com/school/app/security/PerimeterSecurityConfig.java`
  (`.requestMatchers("/api/management/reports/**").hasRole("SCHOOL_MANAGEMENT")` — additive
  alongside the matcher the foundation plan already added for `/api/management/**`, unless
  that one already covers this path, in which case nothing changes here)
- Test: `school-management/school-app/src/test/java/com/school/app/management/ManagementReportControllerTest.java`

**Interfaces:**
- Consumes: `ManagementAccessGuard`; `PdfReportService`/`ExcelReportService` (Tasks 1–2); the
  same data-source methods Plan 2 already wires per module (`StudentService.searchStudents`,
  `UserService.getStaffUsers`, `AttendanceService.getAttendanceByDateAndType` +
  `getAllLeaveRecordsEnriched` + `getAllTeacherLeave`, `FeeService.getClassBillingSummaries` +
  `getRecentPayments`, `AcademicService.searchMarks`, `AcademicService.getAllBoardResults`).
- Produces: `GET /api/management/reports/{reportType}?format=pdf|excel&...filters`.

Report wiring (`reportType` → source method → gating permission → sensitive columns masked
when `SENSITIVE_DATA` is false):

| `ReportType` | Source | `REPORT_*` key | Masked when `SENSITIVE_DATA=false` |
|---|---|---|---|
| `STUDENT_DIRECTORY` | `StudentService.searchStudents` | `REPORT_STUDENTS` | phone, address columns |
| `CLASS_WISE_STUDENTS` | `StudentService.searchStudents` (grouped by class) | `REPORT_STUDENTS` | phone, address columns |
| `STAFF_DIRECTORY` | `UserService.getStaffUsers` | `REPORT_STAFF` | phone, address columns (if present on `UserSummaryDTO`; if that DTO carries no contact fields, this row is a no-op — confirm against the DTO before writing the masking code, don't mask a column that doesn't exist) |
| `STUDENT_ATTENDANCE` | `AttendanceService.getAttendanceByDateAndType` | `REPORT_ATTENDANCE` | none |
| `STAFF_ATTENDANCE` | `AttendanceService.getAttendanceByDateAndType` | `REPORT_ATTENDANCE` | none |
| `FEE_COLLECTION` | `FeeService.getClassBillingSummaries` | `REPORT_FINANCE` | none — already class-level aggregate, not individual |
| `OUTSTANDING_FEES` | per-student outstanding source confirmed in the modules plan's Task 5 | `REPORT_FINANCE` | the individual outstanding-amount column (row-level figure) |
| `PAYMENT_HISTORY` | `FeeService.getRecentPayments` | `REPORT_FINANCE` | the individual payment-amount column (row-level figure) |
| `EXAMINATION_RESULTS` | `AcademicService.searchMarks` | `REPORT_EXAMINATIONS` | none |
| `BOARD_RESULTS` | `AcademicService.getAllBoardResults` | `REPORT_BOARD_RESULTS` | none |
| `STUDENT_LEAVE` | `AttendanceService.getAllLeaveRecordsEnriched` | `REPORT_ATTENDANCE` | none |
| `STAFF_LEAVE` | `AttendanceService.getAllTeacherLeave` | `REPORT_ATTENDANCE` | none |

- [ ] **Step 1: Write the failing tests**

```java
@Test
void allTwelveReportTypesProduceNonEmptyOutput() throws Exception {
    // seed at least one row of underlying data per module for one school; for each ReportType
    // value, with every REPORT_* and SENSITIVE_DATA permission granted, call the endpoint with
    // format=pdf and again with format=excel; assert both responses are non-empty. (Review
    // Focus item 5 — loop over the full enum, not a couple of examples.)
}

@Test
void studentDirectoryOmitsPhoneAndAddressWhenSensitiveDataNotGranted() throws Exception {
    // REPORT_STUDENTS granted, SENSITIVE_DATA not granted; request STUDENT_DIRECTORY as excel;
    // parse the workbook; assert no column header equals "Phone" or "Address", and no cell
    // value equals the seeded student's known phone number. (Review Focus item 1.)
}

@Test
void financeReportsAllRejectedWithoutReportFinance() throws Exception {
    // grant every permission except REPORT_FINANCE; request FEE_COLLECTION, OUTSTANDING_FEES,
    // and PAYMENT_HISTORY in turn; assert 403 for all three. (Review Focus item 2.)
}

@Test
void rejectsUnknownFormat() throws Exception {
    // format=csv; assert 400.
}

@Test
void boardResultsDoesNotLogSensitiveViewEvenWithFlagGranted() throws Exception {
    // every permission including SENSITIVE_DATA granted; request BOARD_RESULTS; assert an
    // audit row for MANAGEMENT_REPORT_DOWNLOADED exists but none for
    // MANAGEMENT_SENSITIVE_DATA_VIEWED. (Review Focus item 4.)
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn -o -q -f school-management/pom.xml -pl school-app -am test -Dtest=ManagementReportControllerTest`
Expected: FAIL.

- [ ] **Step 3: Implement**

Controller: parse `reportType` into the `ReportType` enum (400 on an unknown value), validate
`format` is `pdf` or `excel` (400 otherwise), call
`guard.requirePermission(reportType's REPORT_* key)` to get the `User`, dispatch to a private
method per `ReportType` that calls the source method with `user.getSchoolId()` plus whatever
filter query params that report accepts, maps the result to `(headers, rows)` masking the
columns the table above lists when the user's `SENSITIVE_DATA` permission is false, renders via
`PdfReportService`/`ExcelReportService` depending on `format`, writes the
`MANAGEMENT_REPORT_DOWNLOADED` audit row (and the `MANAGEMENT_SENSITIVE_DATA_VIEWED` row only
when this specific report both has sensitive columns and they were left unmasked), returns the
bytes with the matching `Content-Type`/`Content-Disposition` headers.

- [ ] **Step 4: Run tests to verify they pass**

Run: same command as Step 2. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add school-management/school-app/src/main/java/com/school/app/management/ManagementReportController.java \
        school-management/school-app/src/main/java/com/school/app/management/ReportType.java \
        school-management/school-app/src/main/java/com/school/app/security/PerimeterSecurityConfig.java \
        school-management/school-app/src/test/java/com/school/app/management/ManagementReportControllerTest.java
git commit -m "feat: Report Centre endpoint wiring all 12 reports"
```

---

### Task 4: Frontend — Report Centre page

**Files:**
- Modify: `school-frontend/src/services/managementPortalService.js` (add
  `downloadReport(reportType, format, filters)`)
- Create: `school-frontend/src/pages/management/ManagementReportCentrePage.jsx`
- Modify: `school-frontend/src/layouts/ManagementLayout.jsx` (nav entry — Report Centre is
  visible whenever at least one `REPORT_*` key is granted, not gated by a single key, since it
  is the one module whose visibility isn't a 1:1 permission match)
- Modify: `school-frontend/src/App.jsx` (route)

**Interfaces:**
- Consumes: `GET /api/management/reports/{reportType}` (Task 3).

- [ ] **Step 1: Add `downloadReport`**

Requests the endpoint with `responseType: 'blob'` (or this project's existing equivalent for
binary downloads, if one already exists elsewhere — check before adding a new pattern),
triggers a browser file save with a sensible filename
(`<reportType>-<format>-<date>.pdf|xlsx`).

- [ ] **Step 2: Build the page**

One section per report (grouped under its module, per the design doc's table), each showing
only when the account's matching `REPORT_*` key (from `GET /api/management/me`) is true, with
the report's own filter fields (per Task 3's table — date range / class / section / academic
year / payment method, matching the design doc) and a Download PDF + Download Excel button
pair.

- [ ] **Step 3: Manual verification**

As a test management account with `REPORT_STUDENTS` and `SENSITIVE_DATA` granted, download the
Student Directory as both PDF and Excel; open both; confirm they contain data and, with
`SENSITIVE_DATA` then revoked via the Super Admin panel, confirm a fresh download omits phone/
address.

- [ ] **Step 4: Commit**

```bash
git add school-frontend/src/services/managementPortalService.js \
        school-frontend/src/pages/management/ManagementReportCentrePage.jsx \
        school-frontend/src/layouts/ManagementLayout.jsx school-frontend/src/App.jsx
git commit -m "feat: management portal Report Centre page"
```

---

## Self-Review Notes
- **Spec coverage:** all 12 reports from the design doc's Report Centre table have a row in
  Task 3's wiring table; PDF and Excel are both covered (Tasks 1–2); permission + sensitive-
  data gating and audit logging are covered in Task 3; the frontend is Task 4.
- **Review Focus:** items 1, 2, 4, 5 each have a named test in Task 3; item 3 (`format`
  validation) has its own test in the same task.
- **Type consistency:** `ReportType` enum values match the `reportType` path segment used in
  Task 4's frontend calls and the table's left column exactly.
- **Open item flagged, not guessed:** `OUTSTANDING_FEES`'s exact source method is left to be
  confirmed against the business-modules plan's Task 5 finding rather than named here — that
  plan resolves it first; naming an unverified method here risked repeating the foundation
  plan's one caught mistake.
