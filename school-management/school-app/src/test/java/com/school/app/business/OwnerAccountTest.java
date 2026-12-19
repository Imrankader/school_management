package com.school.app.business;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.school.auth.entity.User;
import com.school.auth.repository.UserRepository;
import com.school.auth.security.JwtUtil;
import com.school.common.enums.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Super Admin creates and manages BUSINESS_OWNER accounts through /api/auth/owner-accounts. */
@SpringBootTest
@AutoConfigureMockMvc
class OwnerAccountTest {

    private static final List<String> EMAILS = List.of("oa-super@example.com", "oa-owner@example.com",
            "oa-owner2@example.com", "oa-teacher@example.com");

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired JwtUtil jwtUtil;
    @Autowired ObjectMapper mapper;

    private String superToken;

    @BeforeEach
    void setUp() {
        clean();
        User s = userRepository.save(User.builder().name("OA Super").email("oa-super@example.com").password("x")
                .role(Role.SUPER_ADMIN).status("ACTIVE").build());
        superToken = "Bearer " + jwtUtil.generateToken(s.getEmail(), "SUPER_ADMIN", s.getId(), null, null, null, null);
    }

    @AfterEach
    void clean() {
        EMAILS.forEach(e -> userRepository.findByEmail(e).ifPresent(userRepository::delete));
    }

    private ResultActions create(String name, String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/owner-accounts").header("Authorization", superToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + name + "\",\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    private long idOf(String email) {
        return userRepository.findByEmail(email).orElseThrow().getId();
    }

    @Test
    void createListSuspendReactivateAndReset() throws Exception {
        create("Owner One", "oa-owner@example.com", "password123").andExpect(status().isCreated());
        login("oa-owner@example.com", "password123").andExpect(status().isOk());

        String list = mockMvc.perform(get("/api/auth/owner-accounts").header("Authorization", superToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode mine = null;
        for (JsonNode n : mapper.readTree(list).get("data")) {
            if ("oa-owner@example.com".equals(n.get("email").asText())) mine = n;
        }
        assertThat(mine).isNotNull();
        assertThat(mine.get("status").asText()).isEqualTo("ACTIVE");
        assertThat(mine.get("name").asText()).isEqualTo("Owner One");

        long id = idOf("oa-owner@example.com");
        mockMvc.perform(patch("/api/auth/owner-accounts/" + id + "/status").header("Authorization", superToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isOk());
        login("oa-owner@example.com", "password123").andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/auth/owner-accounts/" + id + "/status").header("Authorization", superToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());
        login("oa-owner@example.com", "password123").andExpect(status().isOk());

        mockMvc.perform(put("/api/auth/owner-accounts/" + id + "/password").header("Authorization", superToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"newPassword\":\"brand-new-pass\"}"))
                .andExpect(status().isOk());
        login("oa-owner@example.com", "password123").andExpect(status().isBadRequest());
        login("oa-owner@example.com", "brand-new-pass").andExpect(status().isOk());
    }

    @Test
    void suspendedOwnerCannotLogIn() throws Exception {
        create("Owner One", "oa-owner@example.com", "password123").andExpect(status().isCreated());
        mockMvc.perform(patch("/api/auth/owner-accounts/" + idOf("oa-owner@example.com") + "/status")
                .header("Authorization", superToken).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"SUSPENDED\"}")).andExpect(status().isOk());
        login("oa-owner@example.com", "password123").andExpect(status().isBadRequest());
    }

    @Test
    void passwordShorterThanEightIsRefused() throws Exception {
        create("Owner One", "oa-owner@example.com", "short7!").andExpect(status().isBadRequest());
        assertThat(userRepository.findByEmail("oa-owner@example.com")).isEmpty();

        create("Owner One", "oa-owner@example.com", "password123").andExpect(status().isCreated());
        mockMvc.perform(put("/api/auth/owner-accounts/" + idOf("oa-owner@example.com") + "/password")
                .header("Authorization", superToken).contentType(MediaType.APPLICATION_JSON)
                .content("{\"newPassword\":\"short7!\"}")).andExpect(status().isBadRequest());
        login("oa-owner@example.com", "password123").andExpect(status().isOk());
    }

    @Test
    void duplicateEmailIsRefused() throws Exception {
        create("Owner One", "oa-owner@example.com", "password123").andExpect(status().isCreated());
        create("Owner Two", "oa-owner@example.com", "password123").andExpect(status().isBadRequest());
        create("Owner Two", "OA-OWNER@example.com", "password123").andExpect(status().isBadRequest());
    }

    @Test
    void onlyOwnerAccountsCanBeTouchedHere() throws Exception {
        User t = userRepository.save(User.builder().name("OA Teacher").email("oa-teacher@example.com").password("x")
                .role(Role.TEACHER).status("ACTIVE").build());
        mockMvc.perform(patch("/api/auth/owner-accounts/" + t.getId() + "/status").header("Authorization", superToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/auth/owner-accounts/" + t.getId() + "/password").header("Authorization", superToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"newPassword\":\"password123\"}"))
                .andExpect(status().isBadRequest());
        assertThat(userRepository.findById(t.getId()).orElseThrow().getStatus()).isEqualTo("ACTIVE");
        String list = mockMvc.perform(get("/api/auth/owner-accounts").header("Authorization", superToken))
                .andReturn().getResponse().getContentAsString();
        assertThat(list).doesNotContain("oa-teacher@example.com");
    }

    @Test
    void theAnswerNeverContainsThePassword() throws Exception {
        String created = create("Owner One", "oa-owner@example.com", "password123").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String list = mockMvc.perform(get("/api/auth/owner-accounts").header("Authorization", superToken))
                .andReturn().getResponse().getContentAsString();
        for (String body : List.of(created, list)) {
            assertThat(body).doesNotContain("password123").doesNotContainIgnoringCase("\"password\"");
        }
    }
}
