package com.school.attendance.service;

import com.school.attendance.repository.AttendanceRepository;
import com.school.attendance.repository.HolidayRepository;
import com.school.attendance.repository.LeaveRequestRepository;
import com.school.attendance.repository.TeacherLeaveRequestRepository;
import com.school.common.module.SchoolDataModule;
import com.school.common.module.SchoolDataRows;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Attendance, student and teacher leave, and holidays for the school-wide "back up, then clear all data" action.
 * The leave-reason list is setup data and stays.
 */
@Component
@Order(40)
@RequiredArgsConstructor
public class AttendanceSchoolData implements SchoolDataModule {

    static final String ATTENDANCE = "Attendance";
    static final String STUDENT_LEAVE = "Student Leave";
    static final String TEACHER_LEAVE = "Teacher Leave";
    static final String HOLIDAYS = "Holidays";

    private final AttendanceRepository attendanceRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final TeacherLeaveRequestRepository teacherLeaveRequestRepository;
    private final HolidayRepository holidayRepository;

    @Override
    public Map<String, Long> countSchoolData(Long schoolId) {
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put(ATTENDANCE, attendanceRepository.countBySchoolId(schoolId));
        counts.put(STUDENT_LEAVE, leaveRequestRepository.countBySchoolId(schoolId));
        counts.put(TEACHER_LEAVE, teacherLeaveRequestRepository.countBySchoolId(schoolId));
        counts.put(HOLIDAYS, holidayRepository.countBySchoolId(schoolId));
        return counts;
    }

    @Override
    public Map<String, List<Map<String, Object>>> exportSchoolData(Long schoolId) {
        Map<String, List<Map<String, Object>>> data = new LinkedHashMap<>();
        data.put(ATTENDANCE, SchoolDataRows.toRows(attendanceRepository.findBySchoolId(schoolId)));
        data.put(STUDENT_LEAVE, SchoolDataRows.toRows(leaveRequestRepository.findBySchoolIdOrderByCreatedAtDesc(schoolId)));
        data.put(TEACHER_LEAVE, SchoolDataRows.toRows(teacherLeaveRequestRepository.findBySchoolIdOrderByCreatedAtDesc(schoolId)));
        data.put(HOLIDAYS, SchoolDataRows.toRows(holidayRepository.findBySchoolIdOrderByDateAsc(schoolId)));
        return data;
    }

    @Override
    @Transactional(transactionManager = "attendanceTransactionManager")
    public Map<String, Long> clearSchoolData(Long schoolId) {
        Map<String, Long> deleted = new LinkedHashMap<>();
        deleted.put(ATTENDANCE, (long) attendanceRepository.deleteAllBySchoolId(schoolId));
        deleted.put(STUDENT_LEAVE, (long) leaveRequestRepository.deleteAllBySchoolId(schoolId));
        deleted.put(TEACHER_LEAVE, (long) teacherLeaveRequestRepository.deleteAllBySchoolId(schoolId));
        deleted.put(HOLIDAYS, (long) holidayRepository.deleteAllBySchoolId(schoolId));
        return deleted;
    }
}
