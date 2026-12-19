package com.school.auth.repository;

import com.school.auth.entity.ManagementPermission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ManagementPermissionRepository extends JpaRepository<ManagementPermission, Long> {

    Optional<ManagementPermission> findByUserIdAndPermissionKey(Long userId, String permissionKey);

    List<ManagementPermission> findByUserId(Long userId);
}
