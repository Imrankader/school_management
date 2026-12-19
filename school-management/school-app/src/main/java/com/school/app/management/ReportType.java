package com.school.app.management;

import com.school.auth.entity.ManagementPermission;

import java.util.Locale;
import java.util.Optional;

/** The 12 Report Centre reports. The enum name is the {reportType} path segment the frontend calls. */
public enum ReportType {
    STUDENT_DIRECTORY(ManagementPermission.REPORT_STUDENTS, "Student Directory"),
    CLASS_WISE_STUDENTS(ManagementPermission.REPORT_STUDENTS, "Class-wise Student List"),
    STAFF_DIRECTORY(ManagementPermission.REPORT_STAFF, "Staff Directory"),
    STUDENT_ATTENDANCE(ManagementPermission.REPORT_ATTENDANCE, "Student Attendance"),
    STAFF_ATTENDANCE(ManagementPermission.REPORT_ATTENDANCE, "Staff Attendance"),
    FEE_COLLECTION(ManagementPermission.REPORT_FINANCE, "Fee Collection"),
    OUTSTANDING_FEES(ManagementPermission.REPORT_FINANCE, "Outstanding Fees"),
    PAYMENT_HISTORY(ManagementPermission.REPORT_FINANCE, "Payment History"),
    EXAMINATION_RESULTS(ManagementPermission.REPORT_EXAMINATIONS, "Examination Results"),
    BOARD_RESULTS(ManagementPermission.REPORT_BOARD_RESULTS, "Board Results"),
    STUDENT_LEAVE(ManagementPermission.REPORT_ATTENDANCE, "Student Leave"),
    STAFF_LEAVE(ManagementPermission.REPORT_ATTENDANCE, "Staff Leave");

    private final String permissionKey;
    private final String title;

    ReportType(String permissionKey, String title) {
        this.permissionKey = permissionKey;
        this.title = title;
    }

    public String permissionKey() {
        return permissionKey;
    }

    public String title() {
        return title;
    }

    public static Optional<ReportType> parse(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(valueOf(raw.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
