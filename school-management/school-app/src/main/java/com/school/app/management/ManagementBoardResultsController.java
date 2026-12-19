package com.school.app.management;

import com.school.academic.dto.BoardResultDTO;
import com.school.academic.service.AcademicService;
import com.school.auth.entity.ManagementPermission;
import com.school.auth.entity.User;
import com.school.auth.security.ManagementAccessGuard;
import com.school.common.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Read-only Board Results page for the School Management Portal (business-modules plan, Task 7).
 * {@code getAllBoardResults} already includes results shared with this school, per the existing
 * Board Results sharing design -- no extra filtering here, same as the Admin view.
 */
@RestController
@RequestMapping("/api/management/board-results")
public class ManagementBoardResultsController {

    private final ManagementAccessGuard guard;
    private final AcademicService academicService;

    public ManagementBoardResultsController(ManagementAccessGuard guard, AcademicService academicService) {
        this.guard = guard;
        this.academicService = academicService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<BoardResultDTO>>> boardResults() {
        guard.requirePermission(ManagementPermission.MGMT_BOARD_RESULTS);
        User user = guard.requireActiveManagementAccount();
        return ResponseEntity.ok(ApiResponse.success(academicService.getAllBoardResults(user.getSchoolId())));
    }
}
