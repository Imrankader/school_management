package com.school.app.management;

import com.school.auth.dto.SchoolDTO;
import com.school.auth.entity.ManagementPermission;
import com.school.auth.security.ManagementAccessGuard;
import com.school.auth.service.SchoolService;
import com.school.common.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only Subscription page for the School Management Portal (business-modules plan, Task 9).
 * Deliberately has no method mapped to any HTTP verb other than GET: {@link SchoolService} also
 * owns {@code updateSubscription}, two methods away from {@link SchoolService#getOwnSchool()},
 * but nothing here calls it (Review Focus item 5) -- see
 * ManagementSubscriptionControllerTest.controllerExposesNoWriteMethod for the test that keeps
 * this true.
 */
@RestController
@RequestMapping("/api/management/subscription")
public class ManagementSubscriptionController {

    private final ManagementAccessGuard guard;
    private final SchoolService schoolService;

    public ManagementSubscriptionController(ManagementAccessGuard guard, SchoolService schoolService) {
        this.guard = guard;
        this.schoolService = schoolService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<SchoolDTO>> subscription() {
        guard.requirePermission(ManagementPermission.MGMT_SUBSCRIPTION);
        return ResponseEntity.ok(ApiResponse.success(schoolService.getOwnSchool()));
    }
}
