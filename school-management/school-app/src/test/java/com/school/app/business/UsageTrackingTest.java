package com.school.app.business;

import com.school.app.business.store.UsageStore;
import com.school.app.business.usage.UsageRecorder;
import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.repository.UserRepository;
import com.school.auth.security.JwtUtil;
import com.school.common.enums.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class UsageTrackingTest {

    private static final String SCHOOL_NAME = "UsageTrackingTestSchool";
    private static final List<String> EMAILS = List.of("ut-teacher@example.com", "ut-super@example.com", "ut-owner@example.com");

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;
    @Autowired JwtUtil jwtUtil;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired UsageRecorder recorder;
    @Autowired UsageStore usage;
    @Autowired @Qualifier("authDataSource") DataSource auth;

    private long schoolId;
    private String teacherToken;
    private final YearMonth month = YearMonth.now(BusinessConfig.ZONE);

    @BeforeEach
    void setUp() {
        clean();
        BusinessTestSupport.reset(auth);
        recorder.flushNow(); // forget anything an earlier test left in memory
        BusinessTestSupport.reset(auth);
        schoolId = schoolRepository.save(School.builder().name(SCHOOL_NAME).active(true).build()).getId();
        User teacher = userRepository.save(User.builder().name("UT Teacher").email("ut-teacher@example.com")
                .password(passwordEncoder.encode("password123")).role(Role.TEACHER).status("ACTIVE").schoolId(schoolId).build());
        teacherToken = "Bearer " + jwtUtil.generateToken(teacher.getEmail(), "TEACHER", teacher.getId(), null, null, null, schoolId);
    }

    @AfterEach
    void clean() {
        EMAILS.forEach(e -> userRepository.findByEmail(e).ifPresent(userRepository::delete));
        schoolRepository.findAll().stream().filter(s -> SCHOOL_NAME.equals(s.getName())).forEach(schoolRepository::delete);
        BusinessTestSupport.reset(auth);
    }

    private String tokenWithoutSchool(String email, Role role) {
        User u = userRepository.save(User.builder().name("UT " + role).email(email).password("x").role(role).status("ACTIVE").build());
        return "Bearer " + jwtUtil.generateToken(u.getEmail(), role.name(), u.getId(), null, null, null, null);
    }

    @Test
    void aTeacherRequestIsCountedForItsSchool() throws Exception {
        mockMvc.perform(get("/api/students").header("Authorization", teacherToken));
        recorder.flushNow();
        assertThat(usage.usage(month).get(schoolId)[0]).isEqualTo(1);
        assertThat(usage.activeUsers(month).get(schoolId)).isEqualTo(1);
        mockMvc.perform(get("/api/students").header("Authorization", teacherToken));
        recorder.flushNow();
        assertThat(usage.usage(month).get(schoolId)[0]).isEqualTo(2);
        assertThat(usage.activeUsers(month).get(schoolId)).isEqualTo(1);
    }

    @Test
    void superAdminOwnerAnonymousAndHealthCallsAreNotCounted() throws Exception {
        String superToken = tokenWithoutSchool("ut-super@example.com", Role.SUPER_ADMIN);
        String ownerToken = tokenWithoutSchool("ut-owner@example.com", Role.BUSINESS_OWNER);
        mockMvc.perform(get("/api/auth/schools").header("Authorization", superToken));
        mockMvc.perform(get("/api/business/me").header("Authorization", ownerToken));
        mockMvc.perform(get("/api/students")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/health"));
        recorder.flushNow();
        assertThat(usage.usage(month)).isEmpty();
        assertThat(usage.activeUsers(month)).isEmpty();
    }

    private void login(String password, int expected) throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ut-teacher@example.com\",\"password\":\"" + password + "\"}"))
                .andExpect(status().is(expected));
    }

    @Test
    void aLoginIsCountedOnceAndAWrongPasswordIsNot() throws Exception {
        login("password123", 200);
        recorder.flushNow();
        assertThat(usage.usage(month).get(schoolId)[1]).isEqualTo(1);
        login("wrong-password", 400);
        recorder.flushNow();
        assertThat(usage.usage(month).get(schoolId)[1]).isEqualTo(1);
        assertThat(usage.usage(month).get(schoolId)[0]).isZero();
    }
}
