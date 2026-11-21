package com.school.auth.service;

import com.school.auth.repository.VacancyRepository;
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
 * The school's vacancies for the school-wide "back up, then clear all data" action. Logins (admin, teachers),
 * module settings and the school itself are setup data and are never cleared.
 */
@Component
@Order(60)
@RequiredArgsConstructor
public class AuthSchoolData implements SchoolDataModule {

    static final String VACANCIES = "Vacancies";

    private final VacancyRepository vacancyRepository;

    @Override
    public Map<String, Long> countSchoolData(Long schoolId) {
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put(VACANCIES, vacancyRepository.countBySchoolId(schoolId));
        return counts;
    }

    @Override
    public Map<String, List<Map<String, Object>>> exportSchoolData(Long schoolId) {
        Map<String, List<Map<String, Object>>> data = new LinkedHashMap<>();
        data.put(VACANCIES, SchoolDataRows.toRows(vacancyRepository.findBySchoolIdOrderByCreatedAtDesc(schoolId)));
        return data;
    }

    @Override
    @Transactional(transactionManager = "authTransactionManager")
    public Map<String, Long> clearSchoolData(Long schoolId) {
        Map<String, Long> deleted = new LinkedHashMap<>();
        deleted.put(VACANCIES, (long) vacancyRepository.deleteAllBySchoolId(schoolId));
        return deleted;
    }
}
