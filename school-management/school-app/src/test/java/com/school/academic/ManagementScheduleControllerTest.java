package com.school.academic;

import com.school.academic.entity.ClassSchedule;
import com.school.academic.repository.ClassScheduleRepository;
import com.school.auth.entity.ManagementPermission;
import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.ManagementPermissionRepository;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.repository.UserRepository;
import com.school.common.enums.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /api/management/schedule (business-modules plan, Task 4). */
@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
class ManagementScheduleControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;
    @Autowired ManagementPermissionRepository permissionRepository;
    @Autowired ClassScheduleRepository classScheduleRepository;

    private void loginAs(String email) {
        var auth = new UsernamePasswordAuthenticationToken(email, null, List.of());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @BeforeEach
    void removeLeftoverRows() {
        List.of("mgmt-schedule@example.com", "mgmt-schedule-norole@example.com")
                .forEach(email -> userRepository.findByEmail(email).ifPresent(user -> {
                    permissionRepository.deleteAll(permissionRepository.findByUserId(user.getId()));
                    userRepository.delete(user);
                }));
        schoolRepository.findAll().stream()
                .filter(s -> Set.of("MgmtScheduleSchoolA", "MgmtScheduleSchoolB").contains(s.getName()))
                .forEach(s -> {
                    classScheduleRepository.deleteAll(classScheduleRepository.findBySchoolId(s.getId()));
                    schoolRepository.delete(s);
                });
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void returnsOnlyCallingSchoolsScheduleForTheDate() throws Exception {
        School schoolA = schoolRepository.save(School.builder().name("MgmtScheduleSchoolA").build());
        School schoolB = schoolRepository.save(School.builder().name("MgmtScheduleSchoolB").build());
        LocalDate today = LocalDate.now();
        classScheduleRepository.save(ClassSchedule.builder()
                .className("Class 5").section("A").scheduleDate(today).block("A")
                .subjectName("Maths").schoolId(schoolA.getId()).build());
        classScheduleRepository.save(ClassSchedule.builder()
                .className("Class 5").section("A").scheduleDate(today).block("A")
                .subjectName("Science").schoolId(schoolB.getId()).build());

        User mgmt = userRepository.save(User.builder().name("Mgmt Schedule").email("mgmt-schedule@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(schoolA.getId()).build());
        permissionRepository.save(ManagementPermission.builder()
                .userId(mgmt.getId()).permissionKey(ManagementPermission.MGMT_SCHEDULE).allowed(true).build());
        loginAs(mgmt.getEmail());

        mockMvc.perform(get("/api/management/schedule").param("date", today.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].subjectName").value("Maths"));
    }

    @Test
    void rejectsWhenPermissionNotGranted() throws Exception {
        School school = schoolRepository.save(School.builder().name("MgmtScheduleSchoolA").build());
        User mgmt = userRepository.save(User.builder().name("Mgmt Schedule No Role").email("mgmt-schedule-norole@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        loginAs(mgmt.getEmail());

        mockMvc.perform(get("/api/management/schedule"))
                .andExpect(status().isForbidden());
    }
}
