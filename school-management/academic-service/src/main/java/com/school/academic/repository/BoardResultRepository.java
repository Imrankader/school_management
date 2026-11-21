package com.school.academic.repository;

import com.school.academic.entity.BoardResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BoardResultRepository extends JpaRepository<BoardResult, Long> {

    List<BoardResult> findAllByOrderByCreatedAtDesc();

    List<BoardResult> findByStudentId(Long studentId);

    List<BoardResult> findBySchoolIdOrderByCreatedAtDesc(Long schoolId);

    List<BoardResult> findBySchoolIdOrSchoolIdIsNullOrderByCreatedAtDesc(Long schoolId);

    List<BoardResult> findByStudentIdAndSchoolIdOrderByCreatedAtDesc(Long studentId, Long schoolId);

    Optional<BoardResult> findByIdAndSchoolId(Long id, Long schoolId);

    // ---- "back up, then clear all data" (school-wide) ----
    long countBySchoolId(Long schoolId);
    long deleteBySchoolId(Long schoolId); // derived: also removes the subject rows kept in a separate table
}
