package com.school.auth.controller;

import com.school.auth.dto.ManagementPermissionDTO;
import com.school.auth.dto.ManagementProfileDTO;
import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.security.ManagementAccessGuard;
import com.school.auth.service.ManagementAccountService;
import com.school.common.dto.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * The School Management Portal's own API (as opposed to {@code ManagementAccountController},
 * which is the Super Admin's API for administering these accounts). Every endpoint here is a
 * logged-in SCHOOL_MANAGEMENT account acting on its own account/school, so each method starts
 * by calling {@link ManagementAccessGuard#requireActiveManagementAccount()}, which both enforces
 * the role/status check and returns the {@code User} -- no separate lookup needed.
 */
@RestController
@RequestMapping("/api/management")
@RequiredArgsConstructor
public class ManagementPortalController {

    private final ManagementAccessGuard guard;
    private final SchoolRepository schoolRepository;
    private final ManagementAccountService managementAccountService;

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<ManagementProfileDTO>> me() {
        User user = guard.requireActiveManagementAccount();

        String schoolName = schoolRepository.findById(user.getSchoolId())
                .map(School::getName)
                .orElse(null);

        Map<String, Boolean> permissions = managementAccountService.getPermissions(user.getId()).stream()
                .collect(Collectors.toMap(ManagementPermissionDTO::getPermissionKey, ManagementPermissionDTO::isAllowed));

        ManagementProfileDTO profile = ManagementProfileDTO.builder()
                .name(user.getName())
                .designation(user.getDesignation())
                .schoolId(user.getSchoolId())
                .schoolName(schoolName)
                .permissions(permissions)
                .build();

        return ResponseEntity.ok(ApiResponse.success(profile));
    }
}
