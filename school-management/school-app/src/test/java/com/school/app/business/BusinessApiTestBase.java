package com.school.app.business;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.AuditLogRepository;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.repository.UserRepository;
import com.school.auth.security.JwtUtil;
import com.school.common.enums.Role;
import com.school.student.entity.Student;
import com.school.student.repository.StudentRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import javax.sql.DataSource;
import java.time.LocalDate;
import java.util.List;


/**
 * Shared set-up for the owner API tests: an owner account with a token, two small schools, a clean set of
 * business_* tables, and the Oracle price list pointed at a closed port (so no test ever calls out).
 */
@SpringBootTest(properties = {"business.oracle.price-url=http://127.0.0.1:1/prices", "business.oracle.timeout-ms=500"})
@AutoConfigureMockMvc
abstract class BusinessApiTestBase {

    static final String OWNER_EMAIL = "bat-owner@example.com";
    static final String SCHOOL_PREFIX = "BAT School ";

    @Autowired protected MockMvc mockMvc;
    @Autowired protected ObjectMapper mapper;
    @Autowired protected UserRepository userRepository;
    @Autowired protected SchoolRepository schoolRepository;
    @Autowired protected AuditLogRepository auditLogRepository;
    @Autowired protected StudentRepository studentRepository;
    @Autowired protected JwtUtil jwtUtil;
    @Autowired @Qualifier("authDataSource") protected DataSource auth;

    protected User owner;
    protected String ownerToken;
    protected School schoolA;
    protected School schoolB;

    @BeforeEach
    void baseSetUp() {
        cleanUp();
        BusinessTestSupport.reset(auth);
        owner = userRepository.save(User.builder().name("BAT Owner").email(OWNER_EMAIL).password("x")
                .role(Role.BUSINESS_OWNER).status("ACTIVE").build());
        ownerToken = "Bearer " + jwtUtil.generateToken(OWNER_EMAIL, "BUSINESS_OWNER", owner.getId(), null, null, null, null);
        schoolA = schoolRepository.save(School.builder().name(SCHOOL_PREFIX + "A").active(true).build());
        schoolB = schoolRepository.save(School.builder().name(SCHOOL_PREFIX + "B").active(true).build());
    }

    @AfterEach
    void cleanUp() {
        auditLogRepository.findAll().stream().filter(a -> OWNER_EMAIL.equals(a.getActorEmail())).forEach(auditLogRepository::delete);
        userRepository.findByEmail(OWNER_EMAIL).ifPresent(userRepository::delete);
        schoolRepository.findAll().stream().filter(s -> s.getName().startsWith(SCHOOL_PREFIX)).forEach(s -> {
            studentRepository.findAll().stream().filter(st -> s.getId().equals(st.getSchoolId())).forEach(studentRepository::delete);
            schoolRepository.delete(s);
        });
        BusinessTestSupport.reset(auth);
    }

    protected Student addStudent(School school, String name, String phone) {
        return studentRepository.save(Student.builder().admissionNumber("BAT-" + System.nanoTime()).name(name)
                .className("5").section("A").schoolId(school.getId()).phoneNumber(phone).contactNumber(phone).build());
    }

    // ------------------------------------------------------------------ HTTP helpers

    protected JsonNode call(MockHttpServletRequestBuilder request, int expectedStatus) throws Exception {
        var result = mockMvc.perform(request.header("Authorization", ownerToken)).andReturn();
        String body = result.getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(result.getResponse().getStatus())
                .as("status of %s %s -> %s", result.getRequest().getMethod(), result.getRequest().getRequestURI(), body)
                .isEqualTo(expectedStatus);
        return body.isBlank() ? mapper.createObjectNode() : mapper.readTree(body);
    }

    /** GET that must answer 200: returns the "data" part. */
    protected JsonNode getData(String url) throws Exception {
        return call(MockMvcRequestBuilders.get(url), 200).get("data");
    }

    protected JsonNode getAs(String url, int status) throws Exception {
        return call(MockMvcRequestBuilders.get(url), status);
    }

    protected JsonNode postJson(String url, String json, int status) throws Exception {
        return call(MockMvcRequestBuilders.post(url).contentType(MediaType.APPLICATION_JSON).content(json), status);
    }

    protected JsonNode putJson(String url, String json, int status) throws Exception {
        return call(MockMvcRequestBuilders.put(url).contentType(MediaType.APPLICATION_JSON).content(json), status);
    }

    protected JsonNode deleteAs(String url, int status) throws Exception {
        return call(MockMvcRequestBuilders.delete(url), status);
    }

    // ------------------------------------------------------------------ sample data helpers

    protected JsonNode setContract(School school, String price, String setup, String start, String end) throws Exception {
        return putJson("/api/business/schools/" + school.getId() + "/contract",
                "{\"agreedAnnualPrice\":" + price + ",\"setupFee\":" + setup + ",\"startDate\":\"" + start + "\""
                        + (end == null ? "" : ",\"endDate\":\"" + end + "\"") + "}", 200);
    }

    protected JsonNode addPayment(School school, String amount, String type, String paidOn, int status) throws Exception {
        return postJson("/api/business/payments", "{\"schoolId\":" + school.getId() + ",\"amount\":" + amount + ",\"type\":\"" + type
                + "\",\"paidOn\":\"" + paidOn + "\",\"method\":\"UPI\"}", status);
    }

    protected JsonNode addCost(String name, String category, String cycle, String amount, String start, String end, int status) throws Exception {
        return postJson("/api/business/costs", "{\"name\":\"" + name + "\",\"category\":\"" + category + "\",\"provider\":\"AWS\","
                + "\"calcMode\":\"MANUAL\",\"amount\":" + amount + ",\"currency\":\"INR\",\"billingCycle\":\"" + cycle + "\","
                + "\"startDate\":\"" + start + "\"" + (end == null ? "" : ",\"endDate\":\"" + end + "\"")
                + ",\"coveredByCredits\":false}", status);
    }

    protected JsonNode row(JsonNode schoolsData, long schoolId) {
        for (JsonNode n : schoolsData.get("schools")) if (n.get("id").asLong() == schoolId) return n;
        return null;
    }

    protected static LocalDate today() {
        return LocalDate.now(BusinessConfig.ZONE);
    }

    protected static List<String> allReadUrls() {
        return List.of("/api/business/me", "/api/business/overview", "/api/business/schools", "/api/business/payments",
                "/api/business/plans", "/api/business/costs", "/api/business/settings", "/api/business/oracle-prices",
                "/api/business/projection?schools=10,25,50");
    }
}
