package com.school.academic.entity;

import jakarta.persistence.*;
import lombok.*;

/**
 * One subject studied by one class + section (e.g. XI-A studies Physics). Used to pre-select the
 * subject columns of the bulk mark sheet, mainly for XI / XII where each section has its own group.
 * It never limits what an uploaded sheet may contain: every subject column in the sheet is saved.
 *
 * {@code className} is stored as {@link com.school.academic.service.MarkBulkUploadService#classKey}
 * ("11", "LKG") and {@code section} upper-case, so every spelling of the class matches.
 */
@Entity
@Table(name = "section_subjects")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SectionSubject {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "school_id", nullable = false)
    private Long schoolId;

    @Column(name = "class_name", nullable = false, length = 50)
    private String className;

    @Column(name = "section", nullable = false, length = 50)
    private String section;

    @Column(name = "subject_id", nullable = false)
    private Long subjectId;
}
