package com.school.fee.repository;

import com.school.fee.entity.Fee;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Repository for Fee entity.
 */
@Repository
public interface FeeRepository extends JpaRepository<Fee, Long> {

    List<Fee> findByStudentId(Long studentId);

    Optional<Fee> findFirstByStudentId(Long studentId);

    List<Fee> findByClassName(String className);

    Optional<Fee> findByStudentIdAndClassName(Long studentId, String className);

    List<Fee> findByStudentIdIn(Collection<Long> studentIds);

    List<Fee> findByStudentIdAndSchoolId(Long studentId, Long schoolId);

    Optional<Fee> findFirstByStudentIdAndSchoolId(Long studentId, Long schoolId);

    List<Fee> findByClassNameAndSchoolId(String className, Long schoolId);

    List<Fee> findByStudentIdInAndSchoolId(Collection<Long> studentIds, Long schoolId);

    List<Fee> findBySchoolId(Long schoolId);

    Optional<Fee> findByIdAndSchoolId(Long id, Long schoolId);

    /** Same lookup, but takes a row lock so two requests for the same bill are processed one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from Fee f where f.id = :id and f.schoolId = :schoolId")
    Optional<Fee> findByIdAndSchoolIdForUpdate(@Param("id") Long id, @Param("schoolId") Long schoolId);

    // ---- "back up, then clear all data" (school-wide) ----
    long countBySchoolId(Long schoolId);
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("delete from Fee x where x.schoolId = :schoolId")
    int deleteAllBySchoolId(@org.springframework.data.repository.query.Param("schoolId") Long schoolId);
}
