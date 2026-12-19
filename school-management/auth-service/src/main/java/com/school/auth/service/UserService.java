package com.school.auth.service;

import com.school.auth.dto.AuditLogDTO;
import com.school.auth.dto.AuthResponse;
import com.school.auth.dto.LoginRequest;
import com.school.auth.dto.RegisterRequest;
import com.school.auth.dto.UserSummaryDTO;
import com.school.auth.entity.AuditLogEntry;
import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.AuditLogRepository;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.repository.UserRepository;
import com.school.auth.security.JwtUtil;
import com.school.common.enums.Role;
import com.school.common.exception.BadRequestException;
import com.school.common.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Service layer for authentication operations.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final StudentServiceClient studentServiceClient;
    private final AuditLogRepository auditLogRepository;
    private final SchoolRepository schoolRepository;

    /** The email of whoever's JWT is driving the current request, or "system" outside a request. */
    private String currentActorEmail() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return (authentication != null && authentication.getName() != null) ? authentication.getName() : "system";
    }

    /**
     * The acting ADMIN's own school, for endpoints that must only see/act on their own school's
     * accounts (staff list, parent list, password reset, staff delete, audit log). Throws if the
     * caller isn't resolvable to a school (e.g. a SUPER_ADMIN, who has no school of their own and
     * must use the dedicated Super Admin endpoints instead).
     */
    private Long resolveCallerSchoolId() {
        String actorEmail = currentActorEmail();
        Long schoolId = userRepository.findByEmail(actorEmail).map(User::getSchoolId).orElse(null);
        if (schoolId == null) {
            throw new BadRequestException("Could not resolve your school; please log in again.");
        }
        return schoolId;
    }

    /**
     * Blocks login once a school's subscription has lapsed: deactivated outright, or past its
     * end date, or deleted. Null schoolId (SUPER_ADMIN) is let through — there's no school to check.
     * A schoolId whose School row no longer exists means the school was deleted by the Super Admin;
     * its leftover parent accounts must not keep signing in to a school that no longer exists.
     */
    private void assertSchoolSubscriptionActive(Long schoolId) {
        if (schoolId == null) {
            return;
        }
        School school = schoolRepository.findById(schoolId)
                .orElseThrow(() -> new BadRequestException("This school no longer exists. Please contact the administrator."));
        if (!school.isActive()) {
            throw new BadRequestException("Your school's account is inactive. Please contact the administrator.");
        }
        if (school.getSubscriptionEnd() != null && school.getSubscriptionEnd().isBefore(java.time.LocalDate.now())) {
            throw new BadRequestException("Your school's subscription has expired. Please contact the administrator.");
        }
    }

    /**
     * The school a newly-created user should belong to: the acting admin's own school, or
     * (for public self-registration, where there's no acting admin) the sole existing school,
     * if there is exactly one. Returns null otherwise — e.g. a SUPER_ADMIN actor, who has no
     * school of their own, or self-registration once more than one school exists.
     */
    private Long resolveSchoolIdForNewUser() {
        String actorEmail = currentActorEmail();
        if (!"system".equals(actorEmail)) {
            Long actorSchoolId = userRepository.findByEmail(actorEmail).map(User::getSchoolId).orElse(null);
            if (actorSchoolId != null) {
                return actorSchoolId;
            }
        }
        List<School> schools = schoolRepository.findAll();
        return schools.size() == 1 ? schools.get(0).getId() : null;
    }

    private void logAudit(String action, String targetEmail, String targetRole, String details) {
        Long actorSchoolId = userRepository.findByEmail(currentActorEmail()).map(User::getSchoolId).orElse(null);
        auditLogRepository.save(AuditLogEntry.builder()
                .actorEmail(currentActorEmail())
                .action(action)
                .targetEmail(targetEmail)
                .targetRole(targetRole)
                .details(details)
                .createdAt(LocalDateTime.now())
                .schoolId(actorSchoolId)
                .build());
    }

    /**
     * Register a new user. For PARENT role, studentId should be provided.
     */
    public AuthResponse register(RegisterRequest request) {
        // Privileged accounts have their own screens (Super Admin only); this endpoint is for school staff and parents.
        if (request.getRole() != Role.ADMIN && request.getRole() != Role.TEACHER && request.getRole() != Role.PARENT) {
            throw new BadRequestException("This type of account cannot be created here.");
        }
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new BadRequestException("Email is already registered: " + request.getEmail());
        }

        User user = User.builder()
                .name(request.getName())
                .email(request.getEmail())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(request.getRole())
                .studentId(request.getRole() == Role.PARENT ? request.getStudentId() : null)
                .assignedClass(request.getRole() == Role.TEACHER ? request.getAssignedClass() : null)
                .assignedSection(request.getRole() == Role.TEACHER ? request.getAssignedSection() : null)
                .dateOfBirth(request.getRole() != Role.PARENT ? request.getDateOfBirth() : null)
                .schoolId(request.getRole() == Role.SUPER_ADMIN ? null : resolveSchoolIdForNewUser())
                .build();

        User savedUser = userRepository.save(user);
        log.info("Registered new user: {} with role: {}", savedUser.getEmail(), savedUser.getRole());
        if (savedUser.getRole() != Role.PARENT) {
            // Only an authenticated ADMIN can reach this branch for non-PARENT roles (enforced in the controller).
            logAudit("CREATE_STAFF", savedUser.getEmail(), savedUser.getRole().name(), null);
        }

        String token = jwtUtil.generateToken(
                savedUser.getEmail(),
                savedUser.getRole().name(),
                savedUser.getId(),
                savedUser.getStudentId(),
                savedUser.getAssignedClass(),
                savedUser.getAssignedSection(),
                savedUser.getSchoolId()
        );
        return AuthResponse.of(token, savedUser.getId(), savedUser.getName(),
                savedUser.getEmail(), savedUser.getRole(), savedUser.getStudentId(),
                savedUser.getAssignedClass(), savedUser.getAssignedSection(), savedUser.getSchoolId());
    }

    /**
     * Create a parent user with an explicit studentId. Returns 409 if email already exists.
     */
    public AuthResponse createParent(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A user with email '" + request.getEmail() + "' already exists.");
        }
        if (request.getStudentId() == null) {
            throw new BadRequestException("studentId is required when creating a parent account.");
        }

        // Force role = PARENT regardless of what was sent
        User user = User.builder()
                .name(request.getName())
                .email(request.getEmail())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(Role.PARENT)
                .studentId(request.getStudentId())
                .schoolId(resolveSchoolIdForNewUser())
                .build();

        User savedUser = userRepository.save(user);
        log.info("Admin created parent account: {} linked to studentId={}", savedUser.getEmail(), savedUser.getStudentId());

        String token = jwtUtil.generateToken(
                savedUser.getEmail(),
                savedUser.getRole().name(),
                savedUser.getId(),
                savedUser.getStudentId(),
                null,
                null,
                savedUser.getSchoolId()
        );
        return AuthResponse.of(token, savedUser.getId(), savedUser.getName(),
                savedUser.getEmail(), savedUser.getRole(), savedUser.getStudentId(),
                null, null, savedUser.getSchoolId());
    }

    /**
     * Authenticate an existing user and return a JWT token.
     * Supports both email (Admin/Teacher/Parent) and phone number (Parent).
     */
    public AuthResponse login(LoginRequest request) {
        String identifier = request.getPhoneNumber() != null && !request.getPhoneNumber().isBlank()
                ? request.getPhoneNumber().trim()
                : (request.getEmail() != null ? request.getEmail().trim() : "");

        if (identifier.isBlank()) {
            throw new BadRequestException("Email or phone number is required");
        }

        // If identifier does not contain '@' (i.e. is a phone number), route to parent login
        if (!identifier.contains("@")) {
            return parentLogin(com.school.auth.dto.ParentLoginRequest.builder()
                    .phoneNumber(identifier)
                    .password(request.getPassword())
                    .build());
        }

        // Try standard email login
        java.util.Optional<User> userOpt = userRepository.findByEmail(identifier);
        if (userOpt.isEmpty()) {
            // In case a phone number was passed that somehow contained characters or was registered as phone
            try {
                return parentLogin(com.school.auth.dto.ParentLoginRequest.builder()
                        .phoneNumber(identifier)
                        .password(request.getPassword())
                        .build());
            } catch (Exception e) {
                throw new BadRequestException("Invalid email or password");
            }
        }

        User user = userOpt.get();
        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new BadRequestException("Invalid email or password");
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new BadRequestException("This account is not active.");
        }
        assertSchoolSubscriptionActive(user.getSchoolId());

        log.info("User logged in: {}", user.getEmail());
        String token = jwtUtil.generateToken(
                user.getEmail(),
                user.getRole().name(),
                user.getId(),
                user.getStudentId(),
                user.getAssignedClass(),
                user.getAssignedSection(),
                user.getSchoolId()
        );
        return AuthResponse.of(token, user.getId(), user.getName(),
                user.getEmail(), user.getRole(), user.getStudentId(),
                user.getAssignedClass(), user.getAssignedSection(), user.getSchoolId());
    }

    /**
     * Authenticate parent by phone number + password against credentials stored in student-service.
     */
    public AuthResponse parentLogin(com.school.auth.dto.ParentLoginRequest request) {
        if (request.getPhoneNumber() == null || request.getPhoneNumber().trim().isBlank()) {
            throw new BadRequestException("Phone number is required");
        }
        if (request.getPassword() == null || request.getPassword().trim().isBlank()) {
            throw new BadRequestException("Password is required");
        }

        String phone = request.getPhoneNumber().trim();
        com.school.auth.dto.StudentAuthDTO student = studentServiceClient.verifyParentCredentials(phone, request.getPassword());
        if (student == null || student.getStudentId() == null) {
            throw new BadRequestException("Unable to resolve student for these credentials");
        }

        // A parent's login ID is free text on the student record, so it can collide with a staff
        // member's email. Never adopt that staff row as the "parent user": the sync below rewrites
        // its name, password, student link and school, which hijacks the staff account (admin ends
        // up inside a parent's portal and locked out of their own password).
        java.util.Optional<User> userWithThisLoginId = userRepository.findByEmail(phone);
        if (userWithThisLoginId.isPresent() && userWithThisLoginId.get().getRole() != Role.PARENT) {
            log.warn("Parent login refused: login ID {} belongs to a {} account (student {})",
                    phone, userWithThisLoginId.get().getRole(), student.getStudentId());
            throw new BadRequestException(
                    "This parent login ID is the same as a staff account's email. "
                            + "Please ask the school to give this student a different parent login ID.");
        }

        // Find or create parent user in auth-service users table so userId is consistent
        User user = userWithThisLoginId
                .or(() -> userRepository.findFirstByRoleAndStudentId(Role.PARENT, student.getStudentId()))
                .orElseGet(() -> {
                    User newUser = User.builder()
                            .name(student.getStudentName() != null ? student.getStudentName() + " (Parent)" : "Parent")
                            .email(phone)
                            .password(passwordEncoder.encode(request.getPassword()))
                            .role(Role.PARENT)
                            .studentId(student.getStudentId())
                            // Not resolveSchoolIdForNewUser(): this is a public self-service login
                            // with no authenticated actor, and that heuristic falls back to null
                            // once there's more than one school. The student's own schoolId
                            // (resolved via student-service) is the actual source of truth here.
                            .schoolId(student.getSchoolId())
                            .build();
                    return userRepository.save(newUser);
                });

        // Ensure user's studentId, name, phone/email, and schoolId are in sync with the resolved student
        boolean changed = false;
        if (!student.getStudentId().equals(user.getStudentId())) {
            user.setStudentId(student.getStudentId());
            changed = true;
        }
        if (student.getSchoolId() != null && !student.getSchoolId().equals(user.getSchoolId())) {
            user.setSchoolId(student.getSchoolId());
            changed = true;
        }
        if (student.getStudentName() != null && !student.getStudentName().isBlank()) {
            user.setName(student.getStudentName() + " (Parent)");
            changed = true;
        }
        if (!phone.equals(user.getEmail()) && !userRepository.existsByEmail(phone)) {
            user.setEmail(phone);
            changed = true;
        }
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        changed = true;

        if (changed) {
            user = userRepository.save(user);
        }

        assertSchoolSubscriptionActive(user.getSchoolId());

        log.info("Parent logged in successfully: phone={}, studentId={}", phone, student.getStudentId());
        String token = jwtUtil.generateToken(
                user.getEmail(),
                user.getRole().name(),
                user.getId(),
                student.getStudentId(),
                null,
                null,
                user.getSchoolId()
        );
        return AuthResponse.of(token, user.getId(), user.getName(),
                user.getEmail(), user.getRole(), student.getStudentId(),
                null, null, user.getSchoolId());
    }

    /**
     * Fetch all users by role (e.g. all PARENTs for Admin dropdown).
     */
    public List<UserSummaryDTO> getUsersByRole(String roleName) {
        Role role = Role.valueOf(roleName);
        return userRepository.findByRoleAndSchoolId(role, resolveCallerSchoolId()).stream()
                .map(u -> UserSummaryDTO.builder()
                        .id(u.getId())
                        .name(u.getName())
                        .email(u.getEmail())
                        .studentId(u.getStudentId())
                        .build())
                .toList();
    }

    /** Every Admin and Teacher account in the caller's own school, for the admin-facing Staff Accounts page. */
    public List<UserSummaryDTO> getStaffUsers() {
        Long schoolId = resolveCallerSchoolId();
        return java.util.stream.Stream.concat(
                        userRepository.findByRoleAndSchoolId(Role.ADMIN, schoolId).stream(),
                        userRepository.findByRoleAndSchoolId(Role.TEACHER, schoolId).stream())
                .map(u -> UserSummaryDTO.builder()
                        .id(u.getId())
                        .name(u.getName())
                        .email(u.getEmail())
                        .role(u.getRole().name())
                        .assignedClass(u.getAssignedClass())
                        .assignedSection(u.getAssignedSection())
                        .dateOfBirth(u.getDateOfBirth())
                        .build())
                .sorted(java.util.Comparator.comparing(UserSummaryDTO::getRole).thenComparing(UserSummaryDTO::getName))
                .toList();
    }

    /** How far ahead the teacher portal's Birthdays tab looks (same window as the student list). */
    private static final int STAFF_BIRTHDAY_WINDOW_DAYS = 7;

    /**
     * Upcoming birthdays (today .. +7 days) of the caller's school's teachers and admins, for the teacher
     * portal Birthdays tab. Name, role and day/month only -- never the birth year or any other detail.
     */
    public List<java.util.Map<String, Object>> getStaffBirthdays() {
        Long schoolId = resolveCallerSchoolId();
        java.time.LocalDate today = java.time.LocalDate.now();
        List<java.util.Map<String, Object>> out = new java.util.ArrayList<>();
        java.util.stream.Stream.concat(
                        userRepository.findByRoleAndSchoolId(Role.ADMIN, schoolId).stream(),
                        userRepository.findByRoleAndSchoolId(Role.TEACHER, schoolId).stream())
                .forEach(u -> {
                    Integer days = daysUntilBirthday(u.getDateOfBirth(), today);
                    if (days == null || days > STAFF_BIRTHDAY_WINDOW_DAYS) return;
                    java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
                    row.put("id", u.getId());
                    row.put("name", u.getName());
                    row.put("role", u.getRole().name());
                    row.put("day", u.getDateOfBirth().getDayOfMonth());
                    row.put("month", u.getDateOfBirth().getMonthValue());
                    row.put("daysUntil", days);
                    out.add(row);
                });
        out.sort(java.util.Comparator.<java.util.Map<String, Object>, Integer>comparing(r -> (Integer) r.get("daysUntil"))
                .thenComparing(r -> String.valueOf(r.get("name")), String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    /** Days from today until the next birthday (0 = today); a 29 Feb birthday falls on 28 Feb in other years. */
    static Integer daysUntilBirthday(java.time.LocalDate dob, java.time.LocalDate today) {
        if (dob == null) return null;
        java.time.LocalDate next = nextBirthday(dob, today.getYear());
        if (next.isBefore(today)) next = nextBirthday(dob, today.getYear() + 1);
        return (int) java.time.temporal.ChronoUnit.DAYS.between(today, next);
    }

    private static java.time.LocalDate nextBirthday(java.time.LocalDate dob, int year) {
        java.time.YearMonth ym = java.time.YearMonth.of(year, dob.getMonthValue());
        return ym.atDay(Math.min(dob.getDayOfMonth(), ym.lengthOfMonth()));
    }

    /**
     * Admin sets, changes or clears (null) the date of birth of a Teacher or Admin account in their own
     * school. Until now it could only be entered when the account was created.
     */
    public void updateStaffDateOfBirth(Long userId, java.time.LocalDate dateOfBirth) {
        User target = userRepository.findByIdAndSchoolId(userId, resolveCallerSchoolId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));
        if (target.getRole() != Role.TEACHER && target.getRole() != Role.ADMIN) {
            throw new BadRequestException("Only Teacher or Admin accounts have a staff date of birth.");
        }
        if (dateOfBirth != null && (dateOfBirth.isAfter(java.time.LocalDate.now()) || dateOfBirth.getYear() < 1900)) {
            throw new BadRequestException("Please enter a valid date of birth.");
        }
        target.setDateOfBirth(dateOfBirth);
        userRepository.save(target);
        log.info("{} updated date of birth for user id: {} ({})", currentActorEmail(), userId, target.getEmail());
        logAudit("UPDATE_DOB", target.getEmail(), target.getRole().name(), null);
    }

    /**
     * Admin resets any user's password — staff or a parent account created via
     * POST /api/auth/parents. Deliberately scoped to just the password field.
     */
    public void resetPassword(Long userId, String newPassword) {
        if (newPassword == null || newPassword.trim().length() < 4) {
            throw new BadRequestException("Password must be at least 4 characters.");
        }
        User user = userRepository.findByIdAndSchoolId(userId, resolveCallerSchoolId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));
        if (user.getRole() == Role.SCHOOL_MANAGEMENT) {
            throw new BadRequestException("Use the Super Admin management account tools for this account.");
        }
        user.setPassword(passwordEncoder.encode(newPassword.trim()));
        userRepository.save(user);
        log.info("Admin reset password for user id: {} ({})", userId, user.getEmail());
        logAudit("RESET_PASSWORD", user.getEmail(), user.getRole().name(), null);
    }

    /**
     * Admin assigns or changes which class/section a Teacher account is the homeroom teacher
     * for (leave records and the "my class" views are filtered by this). Either field may be
     * blank to clear it. The teacher must log in again to pick up the change, since it is baked
     * into their JWT at login.
     */
    public void updateAssignedClass(Long userId, String assignedClass, String assignedSection) {
        User target = userRepository.findByIdAndSchoolId(userId, resolveCallerSchoolId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));
        if (target.getRole() != Role.TEACHER) {
            throw new BadRequestException("Only Teacher accounts can have an assigned class.");
        }
        target.setAssignedClass(assignedClass == null || assignedClass.isBlank() ? null : assignedClass.trim());
        target.setAssignedSection(assignedSection == null || assignedSection.isBlank() ? null : assignedSection.trim());
        userRepository.save(target);
        log.info("{} updated assigned class for user id: {} ({})", currentActorEmail(), userId, target.getEmail());
        logAudit("UPDATE_CLASS", target.getEmail(), target.getRole().name(), null);
    }

    /**
     * Admin deletes a staff (ADMIN/TEACHER) account. Refuses to delete your own account or the
     * last remaining administrator, so the school can never lock itself out of the admin portal.
     */
    public void deleteStaff(Long userId) {
        String actorEmail = currentActorEmail();
        Long schoolId = resolveCallerSchoolId();
        User target = userRepository.findByIdAndSchoolId(userId, schoolId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        if (target.getRole() != Role.ADMIN && target.getRole() != Role.TEACHER) {
            throw new BadRequestException("Only Admin or Teacher accounts can be deleted here.");
        }
        if (target.getEmail().equalsIgnoreCase(actorEmail)) {
            throw new BadRequestException("You cannot delete your own account.");
        }
        if (target.getRole() == Role.ADMIN && userRepository.findByRoleAndSchoolId(Role.ADMIN, schoolId).size() <= 1) {
            throw new BadRequestException("Cannot delete the last remaining administrator account.");
        }

        userRepository.delete(target);
        log.info("{} deleted {} account: {}", actorEmail, target.getRole(), target.getEmail());
        logAudit("DELETE_STAFF", target.getEmail(), target.getRole().name(), null);
    }

    /** Most recent account-management actions in the caller's own school (staff created/deleted, password resets). ADMIN only. */
    public List<AuditLogDTO> getRecentAuditLog() {
        return auditLogRepository.findBySchoolIdOrderByCreatedAtDesc(resolveCallerSchoolId(), PageRequest.of(0, 100)).stream()
                .map(e -> AuditLogDTO.builder()
                        .id(e.getId())
                        .actorEmail(e.getActorEmail())
                        .action(e.getAction())
                        .targetEmail(e.getTargetEmail())
                        .targetRole(e.getTargetRole())
                        .details(e.getDetails())
                        .createdAt(e.getCreatedAt())
                        .build())
                .toList();
    }
}
