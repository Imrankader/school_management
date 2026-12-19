package com.school.attendance;

import com.school.attendance.controller.AttendanceController;
import com.school.attendance.dto.AttendanceDTO;
import com.school.attendance.security.JwtDecoder;
import com.school.attendance.service.AttendanceService;
import com.school.common.enums.AttendanceStatus;
import com.school.common.enums.PersonType;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * F5: attendance endpoints must enforce ownership/role themselves (a PARENT reads only their own child, school-wide
 * lists and marking attendance are staff-only). Uses a real JwtDecoder with real signed tokens.
 */
class AttendanceControllerAuthorizationTest {

    private static final String SECRET = "unit-test-secret-unit-test-secret-unit-test-secret-1234";

    private AttendanceService service;
    private AttendanceController controller;

    @BeforeEach
    void setUp() {
        service = mock(AttendanceService.class);
        JwtDecoder decoder = new JwtDecoder();
        ReflectionTestUtils.setField(decoder, "jwtSecret", SECRET);
        controller = new AttendanceController(service, decoder);
    }

    private static String bearer(String role, Long studentId) {
        var builder = Jwts.builder().setSubject(role.toLowerCase() + "@test").claim("role", role)
                .claim("userId", 5L).claim("schoolId", 1L)
                .setIssuedAt(new Date()).setExpiration(new Date(System.currentTimeMillis() + 60_000));
        if (studentId != null) builder.claim("studentId", studentId);
        return "Bearer " + builder.signWith(Keys.hmacShaKeyFor(SECRET.getBytes()), SignatureAlgorithm.HS256).compact();
    }

    private static void assertStatus(HttpStatus expected, ResponseEntity<?> actual) {
        assertEquals(expected, HttpStatus.valueOf(actual.getStatusCode().value()));
    }

    // ---- reading one person's attendance -----------------------------------------------------------------

    @Test
    void parentReadsOwnChild() {
        assertStatus(HttpStatus.OK, controller.getAttendanceByPerson(PersonType.STUDENT, 7L, bearer("PARENT", 7L)));
        assertStatus(HttpStatus.OK, controller.getTodayAttendance(PersonType.STUDENT, 7L, bearer("PARENT", 7L)));
    }

    @Test
    void parentCannotReadAnotherChild() {
        assertStatus(HttpStatus.FORBIDDEN, controller.getAttendanceByPerson(PersonType.STUDENT, 8L, bearer("PARENT", 7L)));
        assertStatus(HttpStatus.FORBIDDEN, controller.getTodayAttendance(PersonType.STUDENT, 8L, bearer("PARENT", 7L)));
        verify(service, never()).getAttendanceByPerson(any(), any(), any());
        verify(service, never()).getTodayAttendance(any(), any(), any());
    }

    @Test
    void parentCannotReadATeacherEvenWithTheSameNumericId() {
        assertStatus(HttpStatus.FORBIDDEN, controller.getAttendanceByPerson(PersonType.TEACHER, 7L, bearer("PARENT", 7L)));
    }

    @Test
    void parentWithNoLinkedChildIsDenied() {
        assertStatus(HttpStatus.FORBIDDEN, controller.getAttendanceByPerson(PersonType.STUDENT, 7L, bearer("PARENT", null)));
    }

    @Test
    void staffKeepTheirAccess() {
        assertStatus(HttpStatus.OK, controller.getAttendanceByPerson(PersonType.STUDENT, 8L, bearer("TEACHER", null)));
        assertStatus(HttpStatus.OK, controller.getAttendanceByPerson(PersonType.TEACHER, 4L, bearer("ADMIN", null)));
        assertStatus(HttpStatus.OK, controller.getTodayAttendance(PersonType.STUDENT, 8L, bearer("ADMIN", null)));
    }

    @Test
    void missingOrInvalidTokenIsUnauthorized() {
        assertStatus(HttpStatus.UNAUTHORIZED, controller.getAttendanceByPerson(PersonType.STUDENT, 7L, null));
        assertStatus(HttpStatus.UNAUTHORIZED, controller.getAttendanceByPerson(PersonType.STUDENT, 7L, "Bearer not-a-jwt"));
        assertStatus(HttpStatus.UNAUTHORIZED, controller.getTodayAttendance(PersonType.STUDENT, 7L, null));
    }

    // ---- school-wide lists are staff-only ----------------------------------------------------------------

    @Test
    void parentCannotListSchoolWideAttendance() {
        assertStatus(HttpStatus.FORBIDDEN, controller.getTodayAttendanceAll(PersonType.STUDENT, bearer("PARENT", 7L)));
        assertStatus(HttpStatus.FORBIDDEN, controller.getAttendanceSummary(LocalDate.now(), PersonType.STUDENT, null, null, bearer("PARENT", 7L)));
        verify(service, never()).getTodayAttendanceAll(any(), any());
        verify(service, never()).getAttendanceByDateAndType(any(), any(), any());
    }

    @Test
    void staffCanListSchoolWideAttendance() {
        assertStatus(HttpStatus.OK, controller.getTodayAttendanceAll(PersonType.STUDENT, bearer("TEACHER", null)));
        assertStatus(HttpStatus.OK, controller.getAttendanceSummary(LocalDate.now(), PersonType.STUDENT, null, null, bearer("ADMIN", null)));
    }

    // ---- marking attendance is a write: staff only -------------------------------------------------------

    @Test
    void parentCannotMarkAttendance() {
        AttendanceDTO dto = AttendanceDTO.builder().personType(PersonType.STUDENT).personId(8L)
                .date(LocalDate.now()).status(AttendanceStatus.ABSENT).build();
        assertStatus(HttpStatus.FORBIDDEN, controller.markAttendance(dto, bearer("PARENT", 7L)));
        verify(service, never()).markAttendance(any(), any());
    }

    @Test
    void teacherAndAdminCanMarkAttendance() {
        AttendanceDTO dto = AttendanceDTO.builder().personType(PersonType.STUDENT).personId(8L)
                .date(LocalDate.now()).status(AttendanceStatus.PRESENT).build();
        assertStatus(HttpStatus.CREATED, controller.markAttendance(dto, bearer("TEACHER", null)));
        assertStatus(HttpStatus.CREATED, controller.markAttendance(dto, bearer("ADMIN", null)));
    }
}
