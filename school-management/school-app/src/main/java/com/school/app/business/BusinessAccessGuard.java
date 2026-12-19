package com.school.app.business;

import com.school.auth.entity.User;
import com.school.auth.repository.UserRepository;
import com.school.common.enums.Role;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Access gate for the owner API, the same idea as the School Management gate. The token alone is not enough: the
 * account is read again on every request, so a suspended owner is locked out at once even with a token that has
 * not expired yet.
 */
@Component
public class BusinessAccessGuard {

    private final UserRepository userRepository;

    public BusinessAccessGuard(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /** The current owner account, or a 403. */
    public User requireOwner() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String email = authentication != null ? authentication.getName() : null;
        if (email == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not authenticated.");
        }
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Not authenticated."));
        if (user.getRole() != Role.BUSINESS_OWNER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not an owner account.");
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is not active.");
        }
        return user;
    }
}
