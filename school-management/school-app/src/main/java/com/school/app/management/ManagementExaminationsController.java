package com.school.app.management;

import com.school.academic.dto.MarkDTO;
import com.school.academic.entity.Exam;
import com.school.academic.service.AcademicService;
import com.school.auth.entity.ManagementPermission;
import com.school.auth.entity.User;
import com.school.auth.security.ManagementAccessGuard;
import com.school.common.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Read-only Examinations page for the School Management Portal (business-modules plan, Task 6).
 */
@RestController
@RequestMapping("/api/management/examinations")
public class ManagementExaminationsController {

    private final ManagementAccessGuard guard;
    private final AcademicService academicService;

    public ManagementExaminationsController(ManagementAccessGuard guard, AcademicService academicService) {
        this.guard = guard;
        this.academicService = academicService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<Exam>>> exams() {
        guard.requirePermission(ManagementPermission.MGMT_EXAMINATIONS);
        User user = guard.requireActiveManagementAccount();
        return ResponseEntity.ok(ApiResponse.success(academicService.getAllExams(user.getSchoolId())));
    }

    @GetMapping("/marks")
    public ResponseEntity<ApiResponse<List<MarkDTO>>> marks(
            @RequestParam(value = "className", required = false) String className,
            @RequestParam(value = "section", required = false) String section,
            @RequestParam(value = "examName", required = false) String examName,
            @RequestParam(value = "subjectName", required = false) String subjectName) {
        guard.requirePermission(ManagementPermission.MGMT_EXAMINATIONS);
        User user = guard.requireActiveManagementAccount();
        return ResponseEntity.ok(ApiResponse.success(
                academicService.searchMarks(className, section, examName, subjectName, user.getSchoolId())));
    }
}
