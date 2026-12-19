package com.school.academic.service;

import com.school.academic.dto.SectionSubjectsDTO;
import com.school.academic.entity.SectionSubject;
import com.school.academic.entity.Subject;
import com.school.academic.repository.SectionSubjectRepository;
import com.school.academic.repository.SubjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Which subjects each class + section studies (e.g. XI-A: Physics, Chemistry, Maths, Biology).
 * Only pre-selects the subject columns of the mark sheet template; uploads are never limited by it.
 */
@Service
@RequiredArgsConstructor
public class SectionSubjectService {

    private final SectionSubjectRepository sectionSubjectRepository;
    private final SubjectRepository subjectRepository;

    /** Every configured class + section of the school, subjects in the Subjects master order. */
    public List<SectionSubjectsDTO> getAll(Long schoolId) {
        AcademicService.requireSchoolId(schoolId);
        Map<Long, Integer> order = subjectOrder(schoolId);
        Map<String, SectionSubjectsDTO> byKey = new TreeMap<>();
        for (SectionSubject row : sectionSubjectRepository.findBySchoolId(schoolId)) {
            if (!order.containsKey(row.getSubjectId())) continue; // subject no longer exists
            SectionSubjectsDTO dto = byKey.computeIfAbsent(row.getClassName() + "|" + row.getSection(),
                    k -> SectionSubjectsDTO.builder()
                            .className(row.getClassName())
                            .section(row.getSection())
                            .subjectIds(new ArrayList<>())
                            .build());
            dto.getSubjectIds().add(row.getSubjectId());
        }
        List<SectionSubjectsDTO> result = new ArrayList<>(byKey.values());
        result.forEach(dto -> dto.getSubjectIds().sort(Comparator.comparingInt(order::get)));
        return result;
    }

    /** Subject ids set for one class + section, in the Subjects master order; empty when none are set. */
    public List<Long> getSubjectIds(Long schoolId, String className, String section) {
        AcademicService.requireSchoolId(schoolId);
        String classKey = MarkBulkUploadService.classKey(className);
        String sectionKey = sectionKey(section);
        if (classKey.isEmpty() || sectionKey.isEmpty()) return List.of();
        Map<Long, Integer> order = subjectOrder(schoolId);
        return sectionSubjectRepository.findBySchoolIdAndClassNameAndSection(schoolId, classKey, sectionKey).stream()
                .map(SectionSubject::getSubjectId)
                .filter(order::containsKey)
                .distinct()
                .sorted(Comparator.comparingInt(order::get))
                .toList();
    }

    /** Replaces the subjects of one class + section. An empty list clears it. */
    @Transactional(transactionManager = "academicTransactionManager")
    public SectionSubjectsDTO setSubjectIds(Long schoolId, String className, String section, List<Long> subjectIds) {
        AcademicService.requireSchoolId(schoolId);
        String classKey = MarkBulkUploadService.classKey(className);
        String sectionKey = sectionKey(section);
        if (classKey.isEmpty()) throw new IllegalArgumentException("Class is required.");
        if (sectionKey.isEmpty()) throw new IllegalArgumentException("Section is required.");

        Map<Long, Integer> order = subjectOrder(schoolId);
        List<Long> wanted = new ArrayList<>(new LinkedHashSet<>(subjectIds == null ? List.<Long>of() : subjectIds));
        wanted.removeIf(Objects::isNull);
        for (Long id : wanted) {
            if (!order.containsKey(id)) throw new IllegalArgumentException("Subject not found: " + id);
        }
        wanted.sort(Comparator.comparingInt(order::get));

        sectionSubjectRepository.deleteSection(schoolId, classKey, sectionKey);
        sectionSubjectRepository.flush();
        for (Long id : wanted) {
            sectionSubjectRepository.save(SectionSubject.builder()
                    .schoolId(schoolId)
                    .className(classKey)
                    .section(sectionKey)
                    .subjectId(id)
                    .build());
        }
        return SectionSubjectsDTO.builder().className(classKey).section(sectionKey).subjectIds(wanted).build();
    }

    /** Called when a subject is deleted, so no section keeps pointing at it. */
    @Transactional(transactionManager = "academicTransactionManager")
    public void removeSubject(Long schoolId, Long subjectId) {
        sectionSubjectRepository.deleteBySubject(schoolId, subjectId);
    }

    /** "Section A", " a " -> "A". */
    public static String sectionKey(String section) {
        if (section == null) return "";
        return section.trim().replaceFirst("(?i)^section\\s*", "").trim().toUpperCase(Locale.ROOT);
    }

    private Map<Long, Integer> subjectOrder(Long schoolId) {
        List<Subject> subjects = subjectRepository.findBySchoolId(schoolId);
        Map<Long, Integer> order = new HashMap<>();
        for (int i = 0; i < subjects.size(); i++) order.put(subjects.get(i).getId(), i);
        return order;
    }
}
