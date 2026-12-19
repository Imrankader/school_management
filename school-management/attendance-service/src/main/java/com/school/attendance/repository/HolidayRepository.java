package com.school.attendance.repository;

import com.school.attendance.entity.Holiday;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface HolidayRepository extends JpaRepository<Holiday, Long> {
    List<Holiday> findAllByOrderByDateAsc();

    List<Holiday> findBySchoolIdOrderByDateAsc(Long schoolId);

    Optional<Holiday> findByIdAndSchoolId(Long id, Long schoolId);

    // ---- "back up, then clear all data" (school-wide) ----
    long countBySchoolId(Long schoolId);
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("delete from Holiday x where x.schoolId = :schoolId")
    int deleteAllBySchoolId(@org.springframework.data.repository.query.Param("schoolId") Long schoolId);
}
