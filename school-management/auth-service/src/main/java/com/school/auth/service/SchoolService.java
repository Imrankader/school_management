package com.school.auth.service;

import com.school.auth.dto.CreateSchoolRequest;
import com.school.auth.dto.SchoolDTO;
import com.school.auth.dto.SchoolThemeDTO;
import com.school.auth.dto.UpdateSubscriptionRequest;
import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.repository.UserRepository;
import com.school.common.enums.Role;
import com.school.common.exception.BadRequestException;
import com.school.common.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Super Admin management of Schools (tenants): creating a school + its first School Admin
 * login, listing schools, and editing subscription details.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SchoolService {

    private final SchoolRepository schoolRepository;
    private final UserRepository userRepository;
    private final com.school.auth.repository.SchoolModuleToggleRepository moduleToggleRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional(transactionManager = "authTransactionManager")
    public SchoolDTO createSchool(CreateSchoolRequest request) {
        if (userRepository.existsByEmail(request.getAdminEmail())) {
            throw new BadRequestException("Email is already registered: " + request.getAdminEmail());
        }

        School school = School.builder()
                .name(request.getName())
                .subscriptionStart(request.getSubscriptionStart())
                .subscriptionEnd(request.getSubscriptionEnd())
                .planType(request.getPlanType() != null ? request.getPlanType() : School.PlanType.TRIAL)
                .active(true)
                .build();
        School savedSchool = schoolRepository.save(school);

        User admin = User.builder()
                .name(request.getAdminName())
                .email(request.getAdminEmail())
                .password(passwordEncoder.encode(request.getAdminPassword()))
                .role(Role.ADMIN)
                .schoolId(savedSchool.getId())
                .build();
        userRepository.save(admin);

        log.info("Created school '{}' (id={}) with admin login {}", savedSchool.getName(), savedSchool.getId(), admin.getEmail());
        return toDTO(savedSchool, admin.getEmail());
    }

    public List<SchoolDTO> listSchools() {
        return schoolRepository.findAllByOrderByNameAsc().stream()
                .map(school -> {
                    String adminEmail = userRepository.findFirstBySchoolIdAndRole(school.getId(), Role.ADMIN)
                            .map(User::getEmail)
                            .orElse(null);
                    return toDTO(school, adminEmail);
                })
                .toList();
    }

    @Transactional(transactionManager = "authTransactionManager")
    public SchoolDTO updateSubscription(Long schoolId, UpdateSubscriptionRequest request) {
        School school = schoolRepository.findById(schoolId)
                .orElseThrow(() -> new ResourceNotFoundException("School", "id", schoolId));

        if (request.getSubscriptionStart() != null) {
            school.setSubscriptionStart(request.getSubscriptionStart());
        }
        if (request.getSubscriptionEnd() != null) {
            school.setSubscriptionEnd(request.getSubscriptionEnd());
        }
        if (request.getPlanType() != null) {
            school.setPlanType(request.getPlanType());
        }
        if (request.getActive() != null) {
            school.setActive(request.getActive());
        }
        School saved = schoolRepository.save(school);
        String adminEmail = userRepository.findFirstBySchoolIdAndRole(schoolId, Role.ADMIN)
                .map(User::getEmail)
                .orElse(null);
        return toDTO(saved, adminEmail);
    }

    /**
     * Deletes a school and its login accounts (the admin, and any staff/parent/student accounts
     * created under it) plus its module toggles. Does not touch that school's operational data
     * in the other services (students, marks, attendance, fees, notifications) — those rows stay
     * scoped to a schoolId that no longer resolves to a School, which keeps them isolated from
     * every other school exactly as before, just orphaned rather than actively served.
     */
    @Transactional(transactionManager = "authTransactionManager")
    public void deleteSchool(Long schoolId) {
        School school = schoolRepository.findById(schoolId)
                .orElseThrow(() -> new ResourceNotFoundException("School", "id", schoolId));
        userRepository.deleteBySchoolId(schoolId);
        moduleToggleRepository.deleteBySchoolId(schoolId);
        schoolRepository.delete(school);
        log.info("Deleted school '{}' (id={}) and its user accounts", school.getName(), schoolId);
    }

    /** The caller's own school, read-only (ADMIN role) — resolved from their own User row, never a path/body parameter. */
    public SchoolDTO getOwnSchool() {
        Long schoolId = resolveOwnSchoolId();
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        String email = (authentication != null) ? authentication.getName() : null;
        School school = schoolRepository.findById(schoolId)
                .orElseThrow(() -> new ResourceNotFoundException("School", "id", schoolId));
        return toDTO(school, email);
    }

    /** The caller's own school theme colour (any school role: admin, teacher, parent). */
    public SchoolThemeDTO getOwnTheme() {
        School school = schoolRepository.findById(resolveOwnSchoolId())
                .orElseThrow(() -> new ResourceNotFoundException("School", "id", resolveOwnSchoolId()));
        return SchoolThemeDTO.builder().themeColor(school.getThemeColor()).build();
    }

    /** ADMIN: sets (or, with a null colour, resets) the caller's own school theme colour. */
    @Transactional(transactionManager = "authTransactionManager")
    public SchoolThemeDTO updateOwnTheme(SchoolThemeDTO request) {
        Long schoolId = resolveOwnSchoolId();
        School school = schoolRepository.findById(schoolId)
                .orElseThrow(() -> new ResourceNotFoundException("School", "id", schoolId));
        String color = request.getThemeColor();
        school.setThemeColor(color == null || color.isBlank() ? null : color.toLowerCase());
        School saved = schoolRepository.save(school);
        return SchoolThemeDTO.builder().themeColor(saved.getThemeColor()).build();
    }

    /** Resolves the caller's own schoolId from their User row (never a path/body parameter). */
    public Long resolveOwnSchoolId() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        String email = (authentication != null) ? authentication.getName() : null;
        Long schoolId = email != null
                ? userRepository.findByEmail(email).map(User::getSchoolId).orElse(null)
                : null;
        if (schoolId == null) {
            throw new BadRequestException("Could not resolve your school; please log in again.");
        }
        return schoolId;
    }

    private SchoolDTO toDTO(School school, String adminEmail) {
        return SchoolDTO.builder()
                .id(school.getId())
                .name(school.getName())
                .adminEmail(adminEmail)
                .subscriptionStart(school.getSubscriptionStart())
                .subscriptionEnd(school.getSubscriptionEnd())
                .planType(school.getPlanType())
                .active(school.isActive())
                .createdAt(school.getCreatedAt())
                .build();
    }
}
