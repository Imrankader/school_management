package com.school.notification.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.school.common.exception.BadRequestException;
import com.school.common.module.NotificationModuleApi;
import com.school.notification.dto.NotificationDTO;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * The notification module's in-process API. Mirrors NotificationController.sendNotification for an internal call
 * (no Authorization header): bean validation of the body, schoolId taken from the body.
 */
@Service
@RequiredArgsConstructor
public class NotificationModuleApiImpl implements NotificationModuleApi {

    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;
    private final Validator validator;

    @Override
    public void create(Map<String, Object> notification) {
        NotificationDTO dto = objectMapper.convertValue(notification, NotificationDTO.class);
        if (!validator.validate(dto).isEmpty()) {
            throw new BadRequestException("Input validation failed");
        }
        if (dto.getSchoolId() == null) {
            throw new BadRequestException("schoolId could not be resolved.");
        }
        notificationService.sendNotification(dto, dto.getSchoolId());
    }
}
