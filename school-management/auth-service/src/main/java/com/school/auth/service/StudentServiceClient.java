package com.school.auth.service;

import com.school.auth.dto.StudentAuthDTO;
import com.school.common.exception.BadRequestException;
import com.school.common.module.StudentModuleApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * Verifies parent credentials against the student module. This used to be an HTTP call to student-service; it now
 * calls the student module in-process. Errors keep reaching the caller as a BadRequestException carrying the same
 * message the old code relayed from the student service's error response.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StudentServiceClient {

    private final StudentModuleApi studentModule;

    public StudentAuthDTO verifyParentCredentials(String phoneNumber, String password) {
        Map<String, Object> data;
        try {
            data = studentModule.verifyParentCredentials(phoneNumber, password);
        } catch (BadRequestException e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("student module rejected the parent credentials check: {}", e.getMessage());
            throw new BadRequestException(e.getMessage() != null ? e.getMessage() : "Unknown error");
        }

        if (data == null) {
            throw new BadRequestException("Invalid credentials or response from student service");
        }

        Long studentId = data.get("studentId") != null ? Long.valueOf(data.get("studentId").toString()) : null;
        String studentName = data.get("studentName") != null ? data.get("studentName").toString() : "";
        String admissionNumber = data.get("admissionNumber") != null ? data.get("admissionNumber").toString() : "";
        String className = data.get("className") != null ? data.get("className").toString() : "";
        String section = data.get("section") != null ? data.get("section").toString() : "";
        String phone = data.get("phoneNumber") != null ? data.get("phoneNumber").toString() : "";
        Boolean isActive = data.get("isActive") != null ? Boolean.valueOf(data.get("isActive").toString()) : true;
        Long schoolId = data.get("schoolId") != null ? Long.valueOf(data.get("schoolId").toString()) : null;

        return StudentAuthDTO.builder()
                .studentId(studentId)
                .studentName(studentName)
                .admissionNumber(admissionNumber)
                .className(className)
                .section(section)
                .phoneNumber(phone)
                .isActive(isActive)
                .schoolId(schoolId)
                .build();
    }
}
