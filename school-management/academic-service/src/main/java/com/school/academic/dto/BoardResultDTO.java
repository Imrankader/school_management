package com.school.academic.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BoardResultDTO {

    private Long id;

    // The school this result's student actually belongs to. Required when Super Admin creates or
    // edits a result; every other role's update leaves it untouched. Populated on every read.
    private Long schoolId;

    // Cross-school sharing, set only by Super Admin; independent of (and never implied by) schoolId.
    // sharedWithAll / sharedWithSchoolId are the old single-choice fields, still read for
    // backward compatibility; sharedWithSchoolIds (the checkbox picker) is the current one.
    private Boolean sharedWithAll;
    private Long sharedWithSchoolId;
    private List<Long> sharedWithSchoolIds;

    private Long studentId;

    private String admissionNumber;
    private String studentName;

    @NotBlank(message = "Board is required")
    private String board;

    @NotBlank(message = "Standard is required")
    private String standard;

    @NotBlank(message = "Academic year is required")
    private String academicYear;

    private List<SubjectMarkDTO> subjects;

    private Double totalMarks;

    private String schoolName;
    private String area;
    private String pincode;
    private String schoolPhone;
    private String photo;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
