package com.school.app.web;

import com.school.app.web.SchoolDataService.SchoolDataClearException;
import com.school.auth.entity.AuditLogEntry;
import com.school.auth.repository.AuditLogRepository;
import com.school.auth.security.JwtUtil;
import com.school.common.dto.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The school admin's "back up, then clear all data". ADMIN only, and always for the admin's OWN school: the
 * school comes from the login token, never from the request. Clearing also needs the caller to send the
 * word DELETE, so a stray or scripted call cannot wipe a school.
 */
@RestController
@RequestMapping("/api/school")
public class SchoolDataController {

    private static final Logger log = LoggerFactory.getLogger(SchoolDataController.class);

    private final SchoolDataService schoolDataService;
    private final JwtUtil jwtUtil;
    private final AuditLogRepository auditLogRepository;

    public SchoolDataController(SchoolDataService schoolDataService, JwtUtil jwtUtil, AuditLogRepository auditLogRepository) {
        this.schoolDataService = schoolDataService;
        this.jwtUtil = jwtUtil;
        this.auditLogRepository = auditLogRepository;
    }

    /** GET /api/school/data-summary : how many records of each kind the school has (what Clear would delete). */
    @GetMapping("/data-summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> summary(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        Caller caller = requireAdmin(authHeader);
        Map<String, Long> counts = schoolDataService.summary(caller.schoolId());
        return ResponseEntity.ok(ApiResponse.success(withTotal("counts", counts)));
    }

    /** GET /api/school/data-backup : an Excel copy of everything Clear would delete. */
    @GetMapping("/data-backup")
    public ResponseEntity<byte[]> backup(
            @RequestHeader(value = "Authorization", required = false) String authHeader) throws IOException {
        Caller caller = requireAdmin(authHeader);
        byte[] workbook = schoolDataService.backup(caller.schoolId());
        log.info("School {} data backup downloaded by {} ({} bytes)", caller.schoolId(), caller.email(), workbook.length);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("school-backup-" + LocalDate.now() + ".xlsx").build().toString())
                .body(workbook);
    }

    /** POST /api/school/clear-data with {"confirm":"DELETE"} : permanently deletes the school's records. */
    @PostMapping("/clear-data")
    public ResponseEntity<ApiResponse<Map<String, Object>>> clear(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody(required = false) Map<String, String> body) {
        Caller caller = requireAdmin(authHeader);
        if (body == null || !"DELETE".equals(body.get("confirm"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Type DELETE to confirm clearing all school data.");
        }
        try {
            Map<String, Long> deleted = schoolDataService.clear(caller.schoolId());
            audit(caller, "CLEAR_SCHOOL_DATA", deleted);
            return ResponseEntity.ok(ApiResponse.success("School data cleared", withTotal("deleted", deleted)));
        } catch (SchoolDataClearException e) {
            audit(caller, "CLEAR_SCHOOL_DATA_PARTIAL", e.getDeleted());
            Map<String, Object> data = withTotal("deleted", e.getDeleted());
            data.put("failures", e.getFailures());
            ApiResponse<Map<String, Object>> response = ApiResponse.error(
                    "Some data could not be cleared. Press Clear again to finish. " + String.join("; ", e.getFailures()));
            response.setData(data);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    // ---- helpers ----

    private record Caller(String email, Long schoolId) {
    }

    /** The logged-in school admin, or 403. The school is read from the token only. */
    private Caller requireAdmin(String authHeader) {
        String token = authHeader != null && authHeader.startsWith("Bearer ") ? authHeader.substring(7) : null;
        if (token == null || !jwtUtil.validateToken(token)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Missing or invalid authentication token.");
        }
        String role = jwtUtil.getRoleFromToken(token);
        if (role == null || !(role.equals("ADMIN") || role.equals("ROLE_ADMIN"))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the school Admin can back up or clear school data.");
        }
        Long schoolId = jwtUtil.getSchoolIdFromToken(token);
        if (schoolId == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Could not resolve your school; please log in again.");
        }
        return new Caller(jwtUtil.getEmailFromToken(token), schoolId);
    }

    private Map<String, Object> withTotal(String key, Map<String, Long> counts) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(key, counts);
        out.put("total", counts.values().stream().mapToLong(Long::longValue).sum());
        return out;
    }

    /** Best effort: the data is already gone, so a failing audit write must not turn the answer into an error. */
    private void audit(Caller caller, String action, Map<String, Long> deleted) {
        try {
            String details = deleted.toString();
            auditLogRepository.save(AuditLogEntry.builder()
                    .actorEmail(caller.email())
                    .action(action)
                    .details(details.length() > 250 ? details.substring(0, 250) : details)
                    .createdAt(LocalDateTime.now())
                    .schoolId(caller.schoolId())
                    .build());
        } catch (RuntimeException e) {
            log.warn("Could not write the audit entry for {}: {}", action, e.getMessage());
        }
    }
}
