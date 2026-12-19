package com.school.auth.service;

import com.school.auth.dto.CreateOwnerAccountRequest;
import com.school.auth.dto.OwnerAccountDTO;
import com.school.auth.entity.AuditLogEntry;
import com.school.auth.entity.User;
import com.school.auth.repository.AuditLogRepository;
import com.school.auth.repository.UserRepository;
import com.school.common.enums.Role;
import com.school.common.exception.BadRequestException;
import com.school.common.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * Super Admin management of BUSINESS_OWNER accounts. An owner account has no school and no permissions
 * table: the role alone opens /api/business/**, and nothing else.
 */
@Service
@RequiredArgsConstructor
public class OwnerAccountService {

    static final int MIN_PASSWORD_LENGTH = 8;
    private static final Set<String> VALID_STATUSES = Set.of("ACTIVE", "SUSPENDED");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogRepository auditLogRepository;

    public List<OwnerAccountDTO> list() {
        return userRepository.findByRole(Role.BUSINESS_OWNER).stream().map(this::toDTO).toList();
    }

    public OwnerAccountDTO create(CreateOwnerAccountRequest request) {
        String email = request.getEmail().trim();
        String name = request.getName().trim();
        requirePasswordLength(request.getPassword());
        if (name.isEmpty()) {
            throw new BadRequestException("Name is required");
        }
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new BadRequestException("A user with this email already exists.");
        }
        User saved = userRepository.save(User.builder()
                .name(name)
                .email(email)
                .password(passwordEncoder.encode(request.getPassword()))
                .role(Role.BUSINESS_OWNER)
                .status("ACTIVE")
                .build());
        audit("OWNER_ACCOUNT_CREATED", saved);
        return toDTO(saved);
    }

    public OwnerAccountDTO setStatus(Long id, String newStatus) {
        if (!VALID_STATUSES.contains(newStatus)) {
            throw new BadRequestException("Invalid status: " + newStatus);
        }
        User user = findOwner(id);
        user.setStatus(newStatus);
        User saved = userRepository.save(user);
        audit("SUSPENDED".equals(newStatus) ? "OWNER_ACCOUNT_SUSPENDED" : "OWNER_ACCOUNT_REACTIVATED", saved);
        return toDTO(saved);
    }

    public void resetPassword(Long id, String newPassword) {
        requirePasswordLength(newPassword);
        User user = findOwner(id);
        user.setPassword(passwordEncoder.encode(newPassword));
        audit("OWNER_ACCOUNT_PASSWORD_RESET", userRepository.save(user));
    }

    private User findOwner(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));
        if (user.getRole() != Role.BUSINESS_OWNER) {
            throw new BadRequestException("Only owner accounts can be managed here.");
        }
        return user;
    }

    private static void requirePasswordLength(String password) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new BadRequestException("Password must be at least " + MIN_PASSWORD_LENGTH + " characters.");
        }
    }

    private void audit(String action, User target) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        String actor = (authentication != null && authentication.getName() != null) ? authentication.getName() : "system";
        auditLogRepository.save(AuditLogEntry.builder()
                .actorEmail(actor)
                .action(action)
                .targetEmail(target.getEmail())
                .targetRole(Role.BUSINESS_OWNER.name())
                .createdAt(LocalDateTime.now())
                .build());
    }

    private OwnerAccountDTO toDTO(User user) {
        return OwnerAccountDTO.builder().id(user.getId()).name(user.getName())
                .email(user.getEmail()).status(user.getStatus()).build();
    }
}
