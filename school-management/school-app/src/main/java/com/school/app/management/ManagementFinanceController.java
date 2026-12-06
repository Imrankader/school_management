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

import java.time.LocalDate;
import java.util.List;

/**
 * Read-only Finance page for the School Management Portal (business-modules plan, Task 5).
 * {@link ClassBillingSummaryDTO} already carries a per-class outstanding figure
 * ({@code totalOutstandingAmount}), so no new FeeService aggregation method is needed for the
 * "Outstanding fees" view the design doc also asks for.
 */
@RestController
@RequestMapping("/api/management/finance")
public class ManagementFinanceController {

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
}
