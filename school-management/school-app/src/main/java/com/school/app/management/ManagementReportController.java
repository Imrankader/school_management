package com.school.app.management;

import com.school.auth.entity.AuditLogEntry;
import com.school.auth.entity.User;
import com.school.auth.repository.AuditLogRepository;
import com.school.auth.security.ManagementAccessGuard;
import com.school.common.enums.Role;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;

/**
 * Report Centre: {@code GET /api/management/reports/{reportType}?format=pdf|excel&...filters}.
 * No {@code schoolId} parameter exists -- the school always comes from the signed-in account.
 * The audit trail records every download, plus a separate sensitive-view row only when this
 * particular report actually included unmasked sensitive columns.
 */
@RestController
@RequestMapping("/api/management/reports")
public class ManagementReportController {

    private static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ManagementAccessGuard guard;
    private final ManagementReportBuilder builder;
    private final PdfReportService pdfReportService;
    private final ExcelReportService excelReportService;
    private final ManagementSensitiveData sensitiveData;
    private final AuditLogRepository auditLogRepository;

    public ManagementReportController(ManagementAccessGuard guard, ManagementReportBuilder builder,
                                      PdfReportService pdfReportService, ExcelReportService excelReportService,
                                      ManagementSensitiveData sensitiveData, AuditLogRepository auditLogRepository) {
        this.guard = guard;
        this.builder = builder;
        this.pdfReportService = pdfReportService;
        this.excelReportService = excelReportService;
        this.sensitiveData = sensitiveData;
        this.auditLogRepository = auditLogRepository;
    }

    @GetMapping("/{reportType}")
    public ResponseEntity<byte[]> download(
            @PathVariable("reportType") String reportType,
            @RequestParam(value = "format", required = false) String format,
            @RequestParam(value = "fromDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(value = "toDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(value = "className", required = false) String className,
            @RequestParam(value = "section", required = false) String section,
            @RequestParam(value = "academicYear", required = false) String academicYear,
            @RequestParam(value = "examName", required = false) String examName,
            @RequestParam(value = "paymentMethod", required = false) String paymentMethod) {
        ReportType type = ReportType.parse(reportType)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown report type."));
        guard.requirePermission(type.permissionKey());
        User user = guard.requireActiveManagementAccount();

        String chosenFormat = format == null ? "" : format.trim().toLowerCase(Locale.ROOT);
        if (!chosenFormat.equals("pdf") && !chosenFormat.equals("excel")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "format must be 'pdf' or 'excel'.");
        }

        ManagementReportBuilder.Table table = builder.build(type,
                new ManagementReportBuilder.Filters(fromDate, toDate, className, section, academicYear, examName, paymentMethod),
                user.getSchoolId(), sensitiveData.isGranted(user));

        boolean pdf = chosenFormat.equals("pdf");
        byte[] body = pdf
                ? pdfReportService.render(type.title(), table.headers(), table.rows())
                : excelReportService.render(type.title(), table.headers(), table.rows());

        audit(user, "MANAGEMENT_REPORT_DOWNLOADED", type.name() + " (" + chosenFormat + ")");
        if (table.sensitiveColumnsIncluded() && !table.rows().isEmpty()) {
            sensitiveData.logView(user, type.name() + " report (" + chosenFormat + "): unmasked sensitive columns");
        }

        String filename = type.name().toLowerCase(Locale.ROOT).replace('_', '-') + "-" + LocalDate.now()
                + (pdf ? ".pdf" : ".xlsx");
        return ResponseEntity.ok()
                .contentType(pdf ? MediaType.APPLICATION_PDF : XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .cacheControl(CacheControl.noStore())
                .body(body);
    }

    private void audit(User user, String action, String details) {
        auditLogRepository.save(AuditLogEntry.builder()
                .actorEmail(user.getEmail())
                .action(action)
                .targetRole(Role.SCHOOL_MANAGEMENT.name())
                .details(details)
                .createdAt(LocalDateTime.now())
                .schoolId(user.getSchoolId())
                .build());
    }
}
