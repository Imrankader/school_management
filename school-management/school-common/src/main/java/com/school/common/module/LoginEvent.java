package com.school.common.module;

/**
 * Published after a school user logs in successfully. Lets the owner's usage counting hear about logins without
 * the auth module depending on it. schoolId is never null for a published event.
 */
public record LoginEvent(Long userId, Long schoolId) { }
