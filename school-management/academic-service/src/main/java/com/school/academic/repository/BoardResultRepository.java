package com.school.academic.repository;

import com.school.academic.entity.BoardResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BoardResultRepository extends JpaRepository<BoardResult, Long> {

    List<BoardResult> findAllByOrderByCreatedAtDesc();

    List<BoardResult> findByStudentId(Long studentId);

    List<BoardResult> findBySchoolIdOrderByCreatedAtDesc(Long schoolId);

    /**
     * Everything an Admin/Teacher/Parent of this school may see: results this school owns, plus
     * anything shared with it (to every school, to this school by name — old single-school
     * column or the current multi-select — or, legacy rows saved before ownership was tracked,
     * results with no known owner at all).
     */
    @Query("SELECT b FROM BoardResult b WHERE b.schoolId = :schoolId OR b.schoolId IS NULL "
            + "OR b.sharedWithAll = true OR b.sharedWithSchoolId = :schoolId "
            + "OR :schoolId MEMBER OF b.sharedWithSchoolIds ORDER BY b.createdAt DESC")
    List<BoardResult> findVisibleToSchoolOrderByCreatedAtDesc(@Param("schoolId") Long schoolId);

    List<BoardResult> findByStudentIdAndSchoolIdOrderByCreatedAtDesc(Long studentId, Long schoolId);

    Optional<BoardResult> findByIdAndSchoolId(Long id, Long schoolId);

    // ---- "back up, then clear all data" (school-wide) ----
    long countBySchoolId(Long schoolId);
    long deleteBySchoolId(Long schoolId); // derived: also removes the subject rows kept in a separate table
}
