package com.school.academic;

import com.school.academic.repository.ClassScheduleRepository;
import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.repository.UserRepository;
import com.school.auth.security.JwtUtil;
import com.school.common.enums.Role;
import com.school.notification.repository.NotificationRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Daily Schedule: a session assigned to a teacher is listed for, and alerted to, that teacher only.
 * Real tokens, real controllers, real repositories (the local test database): Rabiya's session must not reach Najima.
 */
@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
class TeacherScheduleVisibilityTest {

    private static final String SCHOOL_NAME = "TeacherScheduleVisibilitySchool";
    private static final List<String> EMAILS = List.of("tsv-admin@example.com", "tsv-rabiya@example.com", "tsv-najima@example.com");

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;
    @Autowired ClassScheduleRepository scheduleRepository;
    @Autowired NotificationRepository notificationRepository;
    @Autowired JwtUtil jwtUtil;

    private Long schoolId;

    @BeforeEach
    void setUp() {
        cleanUp();
        schoolId = schoolRepository.save(School.builder().name(SCHOOL_NAME).build()).getId();
    }

    @AfterEach
    void cleanUp() {
        schoolRepository.findAll().stream().filter(s -> SCHOOL_NAME.equals(s.getName())).forEach(s -> {
            scheduleRepository.deleteAll(scheduleRepository.findBySchoolIdOrderByScheduleDateDescClassNameAscBlockAsc(s.getId()));
            notificationRepository.deleteAll(notificationRepository.findBySchoolIdOrderByCreatedAtDesc(s.getId()));
        });
        EMAILS.forEach(email -> userRepository.findByEmail(email).ifPresent(userRepository::delete));
        schoolRepository.findAll().stream().filter(s -> SCHOOL_NAME.equals(s.getName())).forEach(schoolRepository::delete);
    }

    private User user(String name, String email, Role role) {
        return userRepository.save(User.builder().name(name).email(email).password("x").role(role)
                .status("ACTIVE").schoolId(schoolId).build());
    }

    private String bearer(User u) {
        return "Bearer " + jwtUtil.generateToken(u.getEmail(), u.getRole().name(), u.getId(), null, null, null, schoolId);
    }

    @Test
    void aSessionAssignedToRabiyaReachesOnlyRabiya() throws Exception {
        User admin = user("School Admin", "tsv-admin@example.com", Role.ADMIN);
        User rabiya = user("Rabiya", "tsv-rabiya@example.com", Role.TEACHER);
        User najima = user("Najima", "tsv-najima@example.com", Role.TEACHER);

        mockMvc.perform(post("/api/academic/schedule").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"Class 10\",\"section\":\"A\",\"scheduleDate\":\"2026-12-25\","
                                + "\"block\":\"A\",\"subjectName\":\"Maths\",\"teacherName\":\"Rabiya\"}"))
                .andExpect(status().isCreated());
        // a session nobody is assigned to yet
        mockMvc.perform(post("/api/academic/schedule").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"Class 9\",\"section\":\"B\",\"scheduleDate\":\"2026-12-25\","
                                + "\"block\":\"B\",\"subjectName\":\"Science\"}"))
                .andExpect(status().isCreated());

        // the schedule list
        mockMvc.perform(get("/api/academic/schedule").header("Authorization", bearer(rabiya)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));
        mockMvc.perform(get("/api/academic/schedule").header("Authorization", bearer(najima)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].subjectName").value("Science"));
        mockMvc.perform(get("/api/academic/schedule").header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        // the "Schedule Updates" alerts
        mockMvc.perform(get("/api/notifications/my").param("category", "SCHEDULE").header("Authorization", bearer(rabiya)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].message").value(org.hamcrest.Matchers.containsString("Maths")));
        mockMvc.perform(get("/api/notifications/my").param("category", "SCHEDULE").header("Authorization", bearer(najima)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        // the admin still sees everything that was sent (class alerts + the teacher alert)
        mockMvc.perform(get("/api/notifications/my").param("category", "SCHEDULE").header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));
    }
}
