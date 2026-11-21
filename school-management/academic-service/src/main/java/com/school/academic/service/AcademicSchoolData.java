package com.school.academic.service;

import com.school.academic.entity.BoardResult;
import com.school.academic.repository.BoardResultRepository;
import com.school.academic.repository.ClassScheduleRepository;
import com.school.academic.repository.HomeworkRepository;
import com.school.academic.repository.MarkRepository;
import com.school.common.module.SchoolDataModule;
import com.school.common.module.SchoolDataRows;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Marks, homework, the daily schedule and board results for the school-wide "back up, then clear all data" action.
 * The setup lists (classes, subjects, exams) stay, so marks can be uploaded again straight away. Board results
 * entered by Super Admin for every school (no school) are not this school's data and are never touched.
 */
@Component
@Order(30)
@RequiredArgsConstructor
public class AcademicSchoolData implements SchoolDataModule {

    static final String MARKS = "Marks";
    static final String HOMEWORK = "Homework";
    static final String SCHEDULE = "Daily Schedule";
    static final String BOARD_RESULTS = "Board Results";

    private final MarkRepository markRepository;
    private final HomeworkRepository homeworkRepository;
    private final ClassScheduleRepository classScheduleRepository;
    private final BoardResultRepository boardResultRepository;

    @Override
    public Map<String, Long> countSchoolData(Long schoolId) {
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put(MARKS, markRepository.countBySchoolId(schoolId));
        counts.put(HOMEWORK, homeworkRepository.countBySchoolId(schoolId));
        counts.put(SCHEDULE, classScheduleRepository.countBySchoolId(schoolId));
        counts.put(BOARD_RESULTS, boardResultRepository.countBySchoolId(schoolId));
        return counts;
    }

    @Override
    @Transactional(readOnly = true, transactionManager = "academicTransactionManager")
    public Map<String, List<Map<String, Object>>> exportSchoolData(Long schoolId) {
        Map<String, List<Map<String, Object>>> data = new LinkedHashMap<>();
        data.put(MARKS, SchoolDataRows.toRows(markRepository.findBySchoolId(schoolId)));
        data.put(HOMEWORK, SchoolDataRows.toRows(homeworkRepository.findBySchoolId(schoolId)));
        data.put(SCHEDULE, SchoolDataRows.toRows(classScheduleRepository.findBySchoolId(schoolId)));

        List<BoardResult> boardResults = boardResultRepository.findBySchoolIdOrderByCreatedAtDesc(schoolId);
        List<Map<String, Object>> boardRows = SchoolDataRows.toRows(boardResults, "photo");
        for (int i = 0; i < boardRows.size(); i++) {
            boardRows.get(i).put("Subjects", boardResults.get(i).getSubjects().stream()
                    .map(s -> s.getSubjectName() + ": " + s.getMarks())
                    .collect(Collectors.joining("; ")));
        }
        data.put(BOARD_RESULTS, boardRows);
        return data;
    }

    @Override
    @Transactional(transactionManager = "academicTransactionManager")
    public Map<String, Long> clearSchoolData(Long schoolId) {
        Map<String, Long> deleted = new LinkedHashMap<>();
        deleted.put(MARKS, (long) markRepository.deleteAllBySchoolId(schoolId));
        deleted.put(HOMEWORK, (long) homeworkRepository.deleteAllBySchoolId(schoolId));
        deleted.put(SCHEDULE, (long) classScheduleRepository.deleteAllBySchoolId(schoolId));
        deleted.put(BOARD_RESULTS, boardResultRepository.deleteBySchoolId(schoolId));
        return deleted;
    }
}
