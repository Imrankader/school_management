package com.school.academic.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** The subjects one class + section studies. {@code className} as sent by the page or "XI" style for display. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SectionSubjectsDTO {
    private String className;
    private String section;
    private List<Long> subjectIds;
}
