package com.school.auth.service;

import com.school.auth.entity.User;
import com.school.auth.repository.UserRepository;
import com.school.common.enums.Role;
import com.school.common.module.UserDirectoryApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Stream;

/** The auth module's in-process directory lookups (read-only, always scoped to one school). */
@Service
@RequiredArgsConstructor
public class UserDirectoryApiImpl implements UserDirectoryApi {

    private final UserRepository userRepository;

    @Override
    public String findNameById(Long userId, Long schoolId) {
        if (userId == null || schoolId == null) return null;
        return userRepository.findByIdAndSchoolId(userId, schoolId).map(User::getName).orElse(null);
    }

    @Override
    public List<Long> findStaffIdsByName(Long schoolId, String name) {
        if (schoolId == null || name == null || name.isBlank()) return List.of();
        String wanted = name.trim();
        return Stream.concat(
                        userRepository.findByRoleAndSchoolId(Role.TEACHER, schoolId).stream(),
                        userRepository.findByRoleAndSchoolId(Role.ADMIN, schoolId).stream())
                .filter(u -> u.getName() != null && u.getName().trim().equalsIgnoreCase(wanted))
                .map(User::getId)
                .toList();
    }
}
