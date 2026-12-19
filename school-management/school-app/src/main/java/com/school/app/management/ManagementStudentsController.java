package com.school.app.management;

import com.school.auth.entity.ManagementPermission;
import com.school.auth.entity.User;
import com.school.auth.security.ManagementAccessGuard;
import com.school.common.dto.ApiResponse;
import com.school.student.dto.StudentDTO;
import com.school.student.service.StudentService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Read-only Students page for the School Management Portal (business-modules plan, Task 1).
 * Lives in school-app, not student-service: {@link ManagementAccessGuard} is in auth-service and
 * {@link StudentService} is in student-service, and no business module depends on auth-service
 * (nor auth-service on them) -- only school-app depends on both, so this is the one place that
 * can call both directly without a new cross-module Maven dependency or ModuleApi hop.
 */
@RestController
@RequestMapping("/api/management/students")
public class ManagementStudentsController {

    private final ManagementAccessGuard guard;
    private final StudentService studentService;
    private final ManagementSensitiveData sensitiveData;

    public ManagementStudentsController(ManagementAccessGuard guard, StudentService studentService,
                                        ManagementSensitiveData sensitiveData) {
        this.guard = guard;
        this.studentService = studentService;
        this.sensitiveData = sensitiveData;
    }

    /** Phone numbers and the home address are SENSITIVE_DATA; everything else on the page stays visible. */
    static void maskContactDetails(StudentDTO student) {
        student.setContactNumber(null);
        student.setFatherMobileNumber(null);
        student.setMotherMobileNumber(null);
        student.setGuardianMobileNumber(null);
        student.setPhoneNumber(null);
        student.setAddress(null);
    }

    /** Same response shape as the existing Admin students endpoint (StudentController#searchStudents),
     *  so the frontend's pagination handling is identical: {@code data.data} is the page content,
     *  {@code data.pagination} is {page, pageSize, total, totalPages}. */
    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> search(
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "className", required = false) String className,
            @RequestParam(value = "status", required = false, defaultValue = "All") String status,
            @RequestParam(value = "section", required = false) String section,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "pageSize", defaultValue = "20") int pageSize) {
        guard.requirePermission(ManagementPermission.MGMT_STUDENTS);
        User user = guard.requireActiveManagementAccount();

        PageRequest pageable = PageRequest.of(page - 1, pageSize, Sort.by("name").ascending());
        Page<StudentDTO> result = studentService.searchStudents(
                search, className, status, section, pageable, user.getSchoolId());

        if (sensitiveData.isGranted(user)) {
            if (!result.isEmpty()) {
                sensitiveData.logView(user, "Students list: contact numbers and addresses");
            }
        } else {
            result.getContent().forEach(ManagementStudentsController::maskContactDetails);
        }

        Map<String, Object> pagination = new HashMap<>();
        pagination.put("page", page);
        pagination.put("pageSize", pageSize);
        pagination.put("total", result.getTotalElements());
        pagination.put("totalPages", result.getTotalPages());

        Map<String, Object> data = new HashMap<>();
        data.put("data", result.getContent());
        data.put("pagination", pagination);

        return ResponseEntity.ok(ApiResponse.success(data));
    }

    /** Sections this school's own students actually use in a class -- feeds the Section dropdown. */
    @GetMapping("/sections")
    public ResponseEntity<ApiResponse<List<String>>> sections(@RequestParam("className") String className) {
        guard.requirePermission(ManagementPermission.MGMT_STUDENTS);
        User user = guard.requireActiveManagementAccount();
        return ResponseEntity.ok(ApiResponse.success(
                studentService.getDistinctSectionsForClass(className, user.getSchoolId())));
    }
}
