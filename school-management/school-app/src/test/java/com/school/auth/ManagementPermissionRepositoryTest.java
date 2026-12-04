package com.school.auth;

import com.school.auth.entity.ManagementPermission;
import com.school.auth.repository.ManagementPermissionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ManagementPermissionRepositoryTest {
    @Autowired ManagementPermissionRepository permissionRepository;

    @BeforeEach
    void removeLeftoverRows() {
        permissionRepository.deleteAll(permissionRepository.findByUserId(999L));
    }

    @Test
    void savesAndFindsByUserIdAndKey() {
        permissionRepository.save(ManagementPermission.builder()
                .userId(999L).permissionKey(ManagementPermission.MGMT_STUDENTS).allowed(true).build());
        assertThat(permissionRepository.findByUserIdAndPermissionKey(999L, ManagementPermission.MGMT_STUDENTS))
                .isPresent().get().extracting(ManagementPermission::isAllowed).isEqualTo(true);
        assertThat(permissionRepository.findByUserIdAndPermissionKey(999L, ManagementPermission.MGMT_STAFF))
                .isEmpty();
    }
}
