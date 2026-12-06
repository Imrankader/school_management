package com.school.app.management;

import com.school.auth.entity.ManagementPermission;
import com.school.auth.entity.User;
import com.school.auth.security.ManagementAccessGuard;
import com.school.common.dto.ApiResponse;
import com.school.fee.dto.ClassBillingSummaryDTO;
import com.school.fee.dto.RecentPaymentDTO;
import com.school.fee.service.FeeService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.school.fee.dto.StudentBillingRowDTO;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Read-only Finance page for the School Management Portal (business-modules plan, Task 5).
 * {@link ClassBillingSummaryDTO} already carries a per-class outstanding figure
 * ({@code totalOutstandingAmount}), so no new FeeService aggregation method is needed for the
 * "Outstanding fees" view the design doc also asks for.
 */
@RestController
@RequestMapping("/api/management/finance")
public class ManagementFinanceController {

    private static final int EVERYTHING = 100_000;

    private final ManagementAccessGuard guard;
    private final FeeService feeService;
    private final ManagementSensitiveData sensitiveData;

    public ManagementFinanceController(ManagementAccessGuard guard, FeeService feeService,
                                       ManagementSensitiveData sensitiveData) {
        this.guard = guard;
        this.feeService = feeService;
        this.sensitiveData = sensitiveData;
    }

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<List<ClassBillingSummaryDTO>>> summary() {
        guard.requirePermission(ManagementPermission.MGMT_FINANCE);
        User user = guard.requireActiveManagementAccount();
        return ResponseEntity.ok(ApiResponse.success(feeService.getClassBillingSummaries(user.getSchoolId())));
    }

    @GetMapping("/payments")
    public ResponseEntity<ApiResponse<List<RecentPaymentDTO>>> payments(
            @RequestParam(value = "limit", defaultValue = "50") int limit,
            @RequestParam(value = "fromDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(value = "toDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        guard.requirePermission(ManagementPermission.MGMT_FINANCE);
        User user = guard.requireActiveManagementAccount();
        List<RecentPaymentDTO> payments = feeService.getRecentPayments(limit, fromDate, toDate, user.getSchoolId());
        // The class-level summary above is an aggregate and always shows; an individual payment's
        // amount is SENSITIVE_DATA.
        if (sensitiveData.isGranted(user)) {
            if (!payments.isEmpty()) {
                sensitiveData.logView(user, "Finance payments: individual payment amounts");
            }
        } else {
            payments.forEach(p -> p.setAmountPaid(null));
        }
        return ResponseEntity.ok(ApiResponse.success(payments));
    }

    /**
     * Student-wise fee list (name, class, total, paid, outstanding) with paid/unpaid counts.
     * {@code filter}: all | paid | unpaid (pending or partly paid) | partial | pending | unbilled.
     * Counts and statuses are aggregates and always shown; each student's money amounts are
     * SENSITIVE_DATA and come back null without it.
     */
    @GetMapping("/students")
    public ResponseEntity<ApiResponse<Map<String, Object>>> students(
            @RequestParam(value = "filter", defaultValue = "all") String filter,
            @RequestParam(value = "className", required = false) String className,
            @RequestParam(value = "search", required = false) String search) {
        guard.requirePermission(ManagementPermission.MGMT_FINANCE);
        User user = guard.requireActiveManagementAccount();
        boolean sensitive = sensitiveData.isGranted(user);
        String wanted = filter == null ? "all" : filter.trim().toLowerCase(Locale.ROOT);
        if (!List.of("all", "paid", "unpaid", "partial", "pending", "unbilled").contains(wanted)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown filter.");
        }
        String needle = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);

        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("paid", 0L);
        counts.put("partial", 0L);
        counts.put("pending", 0L);
        counts.put("unbilled", 0L);
        List<Map<String, Object>> rows = new ArrayList<>();

        for (ClassBillingSummaryDTO c : feeService.getClassBillingSummaries(user.getSchoolId())) {
            if (className != null && !className.isBlank() && !className.trim().equalsIgnoreCase(c.getClassName())) {
                continue;
            }
            for (StudentBillingRowDTO s : feeService.getStudentBillingForClass(c.getClassName(), user.getSchoolId())) {
                String bucket = bucketOf(s.getStatus());
                String hay = ((s.getStudentName() == null ? "" : s.getStudentName()) + " "
                        + (s.getAdmissionNumber() == null ? "" : s.getAdmissionNumber())).toLowerCase(Locale.ROOT);
                if (!needle.isEmpty() && !hay.contains(needle)) {
                    continue;
                }
                counts.merge(bucket, 1L, Long::sum);
                boolean show = switch (wanted) {
                    case "all" -> true;
                    case "unpaid" -> bucket.equals("pending") || bucket.equals("partial");
                    default -> bucket.equals(wanted);
                };
                if (!show) {
                    continue;
                }
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("studentName", s.getStudentName());
                row.put("admissionNumber", s.getAdmissionNumber());
                row.put("className", c.getClassName());
                row.put("status", bucket);
                row.put("totalAmount", sensitive ? s.getTotalAmount() : null);
                row.put("paidAmount", sensitive ? s.getPaidAmount() : null);
                row.put("outstandingAmount", sensitive ? s.getOutstandingAmount() : null);
                rows.add(row);
            }
        }
        if (sensitive && !rows.isEmpty()) {
            sensitiveData.logView(user, "Finance students: per-student fee amounts");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("counts", counts);
        body.put("amountsVisible", sensitive);
        body.put("rows", rows);
        return ResponseEntity.ok(ApiResponse.success(body));
    }

    /** Money collected in an optional date range: total, number of payments and a per-method breakdown (aggregates only). */
    @GetMapping("/collection")
    public ResponseEntity<ApiResponse<Map<String, Object>>> collection(
            @RequestParam(value = "fromDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(value = "toDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        guard.requirePermission(ManagementPermission.MGMT_FINANCE);
        User user = guard.requireActiveManagementAccount();
        if (fromDate != null && toDate != null && toDate.isBefore(fromDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "toDate must not be before fromDate.");
        }
        BigDecimal total = BigDecimal.ZERO;
        long count = 0;
        Map<String, BigDecimal> amountByMethod = new TreeMap<>();
        Map<String, Long> countByMethod = new TreeMap<>();
        for (RecentPaymentDTO p : feeService.getRecentPayments(EVERYTHING, fromDate, toDate, user.getSchoolId())) {
            BigDecimal amount = p.getAmountPaid() == null ? BigDecimal.ZERO : p.getAmountPaid();
            String method = p.getPaymentMethod() == null || p.getPaymentMethod().isBlank() ? "Other" : p.getPaymentMethod().trim();
            total = total.add(amount);
            count++;
            amountByMethod.merge(method, amount, BigDecimal::add);
            countByMethod.merge(method, 1L, Long::sum);
        }
        List<Map<String, Object>> byMethod = new ArrayList<>();
        amountByMethod.forEach((method, amount) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("method", method);
            m.put("payments", countByMethod.get(method));
            m.put("amount", amount);
            byMethod.add(m);
        });
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("totalCollected", total);
        body.put("paymentCount", count);
        body.put("byMethod", byMethod);
        return ResponseEntity.ok(ApiResponse.success(body));
    }

    private static String bucketOf(String status) {
        String s = status == null ? "" : status.trim().toLowerCase(Locale.ROOT);
        return switch (s) {
            case "settled" -> "paid";
            case "partially paid" -> "partial";
            case "pending" -> "pending";
            default -> "unbilled";
        };
    }
}
