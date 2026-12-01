package com.school.academic.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A Class X / XII board exam result for one student: the board, standard, academic year,
 * and a variable-length list of subject-wise marks the admin builds up with "Add Subject".
 */
@Entity
@Table(name = "board_results")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BoardResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long studentId;

    private String admissionNumber;

    private String studentName;

    /** STATE_BOARD | CBSE | ICSE */
    @Column(nullable = false)
    private String board;

    /** X | XII */
    @Column(nullable = false)
    private String standard;

    @Column(nullable = false)
    private String academicYear;

    @ElementCollection
    @CollectionTable(name = "board_result_subjects", joinColumns = @JoinColumn(name = "board_result_id"))
    @Builder.Default
    private List<SubjectMark> subjects = new ArrayList<>();

    private Double totalMarks;

    private String schoolName;

    private String area;

    private String pincode;

    private String schoolPhone;

    /** Base64 data URI (e.g. "data:image/jpeg;base64,..."), resized/compressed client-side before upload. */
    @Column(columnDefinition = "TEXT")
    private String photo;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * The school this student actually belongs to (chosen by Super Admin when the result is
     * created — there is no linked student account to derive it from). Required for new rows;
     * never changed except by Super Admin re-assigning a wrongly-entered owner. Rows saved before
     * this field existed as the single source of truth may still have it NULL — those are treated
     * as "owner unknown" and only ever appear under Inter-School Achievers, never under any
     * school's own results.
     */
    private Long schoolId;

    /** Share this result with every school's Admin/Parent/Teacher portals, not just its owner. */
    private Boolean sharedWithAll;

    /** Share this result with one additional specific school (besides its owner). */
    private Long sharedWithSchoolId;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = LocalDateTime.now();
    }

    @Embeddable
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SubjectMark {
        private String subjectName;
        private Double marks;
    }
}
