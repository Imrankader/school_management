package com.school.common.module;

import java.util.List;

/**
 * In-process API of the auth module for the other modules, which only ever need to know WHO a staff member is:
 * the Daily Schedule shows a teacher only the sessions assigned to them, and alerts only the assigned teacher.
 * Implemented by the auth module.
 */
public interface UserDirectoryApi {

    /** Display name of a user of this school, or null when there is no such user. */
    String findNameById(Long userId, Long schoolId);

    /** Ids of the Teacher/Admin accounts of this school whose name equals {@code name} (trimmed, case-insensitive). */
    List<Long> findStaffIdsByName(Long schoolId, String name);
}
