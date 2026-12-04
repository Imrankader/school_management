package com.school.auth.entity;

import jakarta.persistence.*;
import lombok.*;

/**
 * A single permission grant for a management-level user (e.g. "can this user see the Finance
 * module"). One row per (userId, permissionKey); the key is one of the constants below.
 */
@Entity
@Table(name = "management_permissions",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "permission_key"}))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ManagementPermission {

    public static final String MGMT_OVERVIEW = "MGMT_OVERVIEW";
    public static final String MGMT_STUDENTS = "MGMT_STUDENTS";
    public static final String MGMT_STAFF = "MGMT_STAFF";
    public static final String MGMT_ATTENDANCE = "MGMT_ATTENDANCE";
    public static final String MGMT_SCHEDULE = "MGMT_SCHEDULE";
    public static final String MGMT_FINANCE = "MGMT_FINANCE";
    public static final String MGMT_EXAMINATIONS = "MGMT_EXAMINATIONS";
    public static final String MGMT_BOARD_RESULTS = "MGMT_BOARD_RESULTS";
    public static final String MGMT_NOTIFICATIONS = "MGMT_NOTIFICATIONS";
    public static final String MGMT_SUBSCRIPTION = "MGMT_SUBSCRIPTION";
    public static final String REPORT_STUDENTS = "REPORT_STUDENTS";
    public static final String REPORT_STAFF = "REPORT_STAFF";
    public static final String REPORT_ATTENDANCE = "REPORT_ATTENDANCE";
    public static final String REPORT_FINANCE = "REPORT_FINANCE";
    public static final String REPORT_EXAMINATIONS = "REPORT_EXAMINATIONS";
    public static final String REPORT_BOARD_RESULTS = "REPORT_BOARD_RESULTS";
    public static final String SENSITIVE_DATA = "SENSITIVE_DATA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "permission_key", nullable = false)
    private String permissionKey;

    @Column(nullable = false)
    private boolean allowed;
}
