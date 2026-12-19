package com.school.common.module;

import java.util.Map;

/**
 * In-process API of the notification module, used by the attendance module instead of the old HTTP call to
 * notification-service. Implemented by the notification module.
 */
public interface NotificationModuleApi {

    /**
     * POST /api/notifications without an Authorization header: the body carries its own schoolId.
     * {@code notification} is the JSON body as a Map (date, audience, message, schoolId, optional targetStudentId).
     * Throws if the endpoint would have answered with an error status.
     */
    void create(Map<String, Object> notification);
}
