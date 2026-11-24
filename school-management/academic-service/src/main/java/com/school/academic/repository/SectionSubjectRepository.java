package com.school.academic.repository;

import com.school.academic.entity.SectionSubject;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SectionSubjectRepository extends JpaRepository<SectionSubject, Long> {

    List<SectionSubject> findBySchoolId(Long schoolId);

    List<SectionSubject> findBySchoolIdAndClassNameAndSection(Long schoolId, String className, String section);

    @Modifying
    @Query("DELETE FROM SectionSubject s WHERE s.schoolId = :schoolId AND s.className = :className AND s.section = :section")
    int deleteSection(@Param("schoolId") Long schoolId, @Param("className") String className, @Param("section") String section);

    @Modifying
    @Query("DELETE FROM SectionSubject s WHERE s.schoolId = :schoolId AND s.subjectId = :subjectId")
    int deleteBySubject(@Param("schoolId") Long schoolId, @Param("subjectId") Long subjectId);
}
