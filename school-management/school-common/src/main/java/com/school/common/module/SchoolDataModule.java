package com.school.common.module;

import java.util.List;
import java.util.Map;

/**
 * What one module (students, billing, marks, ...) stores for a single school, for the admin's
 * "back up, then clear all data" action. Each module keeps its own database, so each implements this
 * for its own tables; the app orchestrates them. Every method only ever touches the given school.
 *
 * Keys of the returned maps are the dataset names the admin sees ("Students", "Payments", ...).
 * Setup data (logins, module settings, classes, subjects, exams, leave reasons) is not part of it.
 */
public interface SchoolDataModule {

    /** How many records of each dataset the school has. */
    Map<String, Long> countSchoolData(Long schoolId);

    /** Every record of each dataset as plain rows (readable column name to value) for the backup workbook. */
    Map<String, List<Map<String, Object>>> exportSchoolData(Long schoolId);

    /** Permanently deletes the school's records of each dataset; returns how many were deleted per dataset. */
    Map<String, Long> clearSchoolData(Long schoolId);
}
