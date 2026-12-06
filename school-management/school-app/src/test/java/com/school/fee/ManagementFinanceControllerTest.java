package com.school.fee;

import com.school.auth.entity.ManagementPermission;
import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.AuditLogRepository;
import com.school.auth.repository.ManagementPermissionRepository;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.repository.UserRepository;
import com.school.common.enums.Role;
import com.school.fee.entity.Payment;
import com.school.fee.repository.PaymentRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /api/management/finance/summary and /payments (business-modules plan, Task 5). */
@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
class ManagementFinanceControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;
    @Autowired ManagementPermissionRepository permissionRepository;
    @Autowired PaymentRepository paymentRepository;
    @Autowired AuditLogRepository auditLogRepository;

    private void loginAs(String email) {
        var auth = new UsernamePasswordAuthenticationToken(email, null, List.of());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @BeforeEach
    void removeLeftoverRows() {
        List.of("mgmt-finance@example.com", "mgmt-finance-norole@example.com",
                        "mgmt-finance-nosens@example.com", "mgmt-finance-sens@example.com")
                .forEach(email -> userRepository.findByEmail(email).ifPresent(user -> {
                    permissionRepository.deleteAll(permissionRepository.findByUserId(user.getId()));
                    userRepository.delete(user);
                }));
        schoolRepository.findAll().stream()
                .filter(s -> "MgmtFinanceSchool".equals(s.getName()))
                .forEach(s -> {
                    paymentRepository.deleteAll(paymentRepository.findBySchoolId(s.getId()));
                    schoolRepository.delete(s);
                });
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void bothEndpointsWorkUnderTheGrantedPermission() throws Exception {
        School school = schoolRepository.save(School.builder().name("MgmtFinanceSchool").build());
        User mgmt = userRepository.save(User.builder().name("Mgmt Finance").email("mgmt-finance@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        permissionRepository.save(ManagementPermission.builder()
                .userId(mgmt.getId()).permissionKey(ManagementPermission.MGMT_FINANCE).allowed(true).build());
        loginAs(mgmt.getEmail());

        mockMvc.perform(get("/api/management/finance/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());

        mockMvc.perform(get("/api/management/finance/payments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());
    }

    private User seedManagerAndOnePayment(String email, boolean grantSensitive) {
        School school = schoolRepository.save(School.builder().name("MgmtFinanceSchool").build());
        User mgmt = userRepository.save(User.builder().name("Mgmt Finance").email(email)
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        permissionRepository.save(ManagementPermission.builder()
                .userId(mgmt.getId()).permissionKey(ManagementPermission.MGMT_FINANCE).allowed(true).build());
        if (grantSensitive) {
            permissionRepository.save(ManagementPermission.builder()
                    .userId(mgmt.getId()).permissionKey(ManagementPermission.SENSITIVE_DATA).allowed(true).build());
        }
        paymentRepository.save(Payment.builder().feeId(999_001L).studentId(999_002L)
                .amountPaid(new BigDecimal("1234.00")).paymentDate(LocalDate.now()).schoolId(school.getId()).build());
        loginAs(email);
        return mgmt;
    }

    private long sensitiveViewRowsBy(String actorEmail) {
        return auditLogRepository.findAll().stream()
                .filter(e -> "MANAGEMENT_SENSITIVE_DATA_VIEWED".equals(e.getAction()) && actorEmail.equals(e.getActorEmail()))
                .count();
    }

    @Test
    void individualPaymentAmountsAreAbsentWithoutSensitiveData() throws Exception {
        User mgmt = seedManagerAndOnePayment("mgmt-finance-nosens@example.com", false);

        mockMvc.perform(get("/api/management/finance/payments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].studentName").exists())
                .andExpect(jsonPath("$.data[0].amountPaid").doesNotExist());
        assertThat(sensitiveViewRowsBy(mgmt.getEmail())).isZero();
    }

    @Test
    void individualPaymentAmountsShowAndTheViewIsAuditedWithSensitiveData() throws Exception {
        User mgmt = seedManagerAndOnePayment("mgmt-finance-sens@example.com", true);
        long before = sensitiveViewRowsBy(mgmt.getEmail());

        mockMvc.perform(get("/api/management/finance/payments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].amountPaid").value(1234.0));
        assertThat(sensitiveViewRowsBy(mgmt.getEmail())).isEqualTo(before + 1);
    }

    @Test
    void collectionSummaryIsAnAggregateAndShowsWithoutSensitiveData() throws Exception {
        seedManagerAndOnePayment("mgmt-finance-nosens@example.com", false);

        mockMvc.perform(get("/api/management/finance/collection"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCollected").value(1234.0))
                .andExpect(jsonPath("$.data.paymentCount").value(1))
                .andExpect(jsonPath("$.data.byMethod").isArray());
        // A range that excludes the payment collects nothing.
        mockMvc.perform(get("/api/management/finance/collection")
                        .param("fromDate", LocalDate.now().plusDays(1).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.paymentCount").value(0));
        // Reversed range is a 400.
        mockMvc.perform(get("/api/management/finance/collection")
                        .param("fromDate", "2026-12-05").param("toDate", "2026-12-01"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void studentFeeListReportsCountsAndHidesAmountsWithoutSensitiveData() throws Exception {
        seedManagerAndOnePayment("mgmt-finance-nosens@example.com", false);
        mockMvc.perform(get("/api/management/finance/students"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.amountsVisible").value(false))
                .andExpect(jsonPath("$.data.counts.paid").value(0))
                .andExpect(jsonPath("$.data.rows").isArray());
        mockMvc.perform(get("/api/management/finance/students").param("filter", "bogus"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void studentFeeListFlagsAmountsVisibleWithSensitiveData() throws Exception {
        seedManagerAndOnePayment("mgmt-finance-sens@example.com", true);
        mockMvc.perform(get("/api/management/finance/students").param("filter", "unpaid"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.amountsVisible").value(true));
    }

    @Test
    void rejectsBothEndpointsWhenPermissionNotGranted() throws Exception {
        School school = schoolRepository.save(School.builder().name("MgmtFinanceSchool").build());
        User mgmt = userRepository.save(User.builder().name("Mgmt Finance No Role").email("mgmt-finance-norole@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        loginAs(mgmt.getEmail());

        mockMvc.perform(get("/api/management/finance/summary"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/management/finance/payments"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/management/finance/students"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/management/finance/collection"))
                .andExpect(status().isForbidden());
    }
}
