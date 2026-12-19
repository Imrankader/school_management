package com.school.notification.service;

import com.school.common.module.SchoolDataModule;
import com.school.common.module.SchoolDataRows;
import com.school.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Notifications for the school-wide "back up, then clear all data" action. */
@Component
@Order(50)
@RequiredArgsConstructor
public class NotificationSchoolData implements SchoolDataModule {

    static final String NOTIFICATIONS = "Notifications";

    private final NotificationRepository notificationRepository;

    @Override
    public Map<String, Long> countSchoolData(Long schoolId) {
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put(NOTIFICATIONS, notificationRepository.countBySchoolId(schoolId));
        return counts;
    }

    @Override
    public Map<String, List<Map<String, Object>>> exportSchoolData(Long schoolId) {
        Map<String, List<Map<String, Object>>> data = new LinkedHashMap<>();
        data.put(NOTIFICATIONS, SchoolDataRows.toRows(notificationRepository.findBySchoolIdOrderByCreatedAtDesc(schoolId)));
        return data;
    }

    @Override
    @Transactional(transactionManager = "notificationTransactionManager")
    public Map<String, Long> clearSchoolData(Long schoolId) {
        Map<String, Long> deleted = new LinkedHashMap<>();
        deleted.put(NOTIFICATIONS, (long) notificationRepository.deleteAllBySchoolId(schoolId));
        return deleted;
    }
}
