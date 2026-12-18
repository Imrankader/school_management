package com.school.auth;

import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.repository.UserRepository;
import com.school.common.enums.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /api/auth/staff-birthdays (teacher portal Birthdays tab) and PUT /api/auth/staff/{id}/date-of-birth. */
@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
class StaffBirthdaysTest {

    private static final List<String> EMAILS = List.of(
            "sb-teacher-soon@example.com", "sb-teacher-nodob@example.com", "sb-admin-far@example.com",
            "sb-other-school@example.com");

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;

    private void loginAs(String email) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(email, null, List.of()));
    }

    private User save(String name, String email, Role role, Long schoolId, LocalDate dob) {
        return userRepository.save(User.builder().name(name).email(email).password("x").role(role)
                .status("ACTIVE").schoolId(schoolId).dateOfBirth(dob).build());
    }

    @BeforeEach
    void cleanBefore() {
        cleanUp();
    }

    @AfterEach
    void cleanAfter() {
        cleanUp();
    }

    private void cleanUp() {
        SecurityContextHolder.clearContext();
        EMAILS.forEach(email -> userRepository.findByEmail(email).ifPresent(userRepository::delete));
        schoolRepository.findAll().stream()
                .filter(s -> s.getName().startsWith("StaffBirthdaysSchool"))
                .forEach(schoolRepository::delete);
    }

    @Test
    void listsOnlyThisSchoolsStaffWithABirthdayInTheNextSevenDays() throws Exception {
        School school = schoolRepository.save(School.builder().name("StaffBirthdaysSchool A").build());
        School other = schoolRepository.save(School.builder().name("StaffBirthdaysSchool B").build());
        LocalDate today = LocalDate.now();
        save("Soon Teacher", "sb-teacher-soon@example.com", Role.TEACHER, school.getId(), today.minusYears(30).plusDays(2));
        save("No Date Teacher", "sb-teacher-nodob@example.com", Role.TEACHER, school.getId(), null);
        save("Far Admin", "sb-admin-far@example.com", Role.ADMIN, school.getId(), today.minusYears(40).plusDays(30));
        save("Other School Teacher", "sb-other-school@example.com", Role.TEACHER, other.getId(), today.minusYears(30).plusDays(1));
        loginAs("sb-teacher-nodob@example.com");

        mockMvc.perform(get("/api/auth/staff-birthdays"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].name").value("Soon Teacher"))
                .andExpect(jsonPath("$.data[0].role").value("TEACHER"))
                .andExpect(jsonPath("$.data[0].daysUntil").value(2))
                .andExpect(jsonPath("$.data[0].day").value(today.plusDays(2).getDayOfMonth()))
                .andExpect(jsonPath("$.data[0].dateOfBirth").doesNotExist());
    }

    @Test
    void adminCanSetAndClearAStaffDateOfBirthButNotAFutureOne() throws Exception {
        School school = schoolRepository.save(School.builder().name("StaffBirthdaysSchool A").build());
        User teacher = save("No Date Teacher", "sb-teacher-nodob@example.com", Role.TEACHER, school.getId(), null);
        save("Far Admin", "sb-admin-far@example.com", Role.ADMIN, school.getId(), null);
        loginAs("sb-admin-far@example.com");

        mockMvc.perform(put("/api/auth/staff/" + teacher.getId() + "/date-of-birth")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"dateOfBirth\":\"1990-05-17\"}"))
                .andExpect(status().isOk());
        assertEquals(LocalDate.of(1990, 5, 17), userRepository.findById(teacher.getId()).orElseThrow().getDateOfBirth());

        mockMvc.perform(put("/api/auth/staff/" + teacher.getId() + "/date-of-birth")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"dateOfBirth\":\"" + LocalDate.now().plusDays(1) + "\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/auth/staff/" + teacher.getId() + "/date-of-birth")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"dateOfBirth\":\"\"}"))
                .andExpect(status().isOk());
        assertNull(userRepository.findById(teacher.getId()).orElseThrow().getDateOfBirth());
    }
}
