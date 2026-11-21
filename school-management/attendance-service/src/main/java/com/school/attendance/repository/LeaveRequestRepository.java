package com.school.attendance.repository;

import com.school.attendance.entity.LeaveRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {
    List<LeaveRequest> findByParentId(Long parentId);
    List<LeaveRequest> findByStudentId(Long studentId);
    List<LeaveRequest> findByStudentIdOrderByCreatedAtDesc(Long studentId);
    List<LeaveRequest> findAllByOrderByCreatedAtDesc();

    List<LeaveRequest> findByParentIdAndSchoolId(Long parentId, Long schoolId);
    List<LeaveRequest> findByStudentIdAndSchoolIdOrderByCreatedAtDesc(Long studentId, Long schoolId);
    List<LeaveRequest> findBySchoolIdOrderByCreatedAtDesc(Long schoolId);
    Optional<LeaveRequest> findByIdAndSchoolId(Long id, Long schoolId);

    // ---- "back up, then clear all data" (school-wide) ----
    long countBySchoolId(Long schoolId);
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("delete from LeaveRequest x where x.schoolId = :schoolId")
    int deleteAllBySchoolId(@org.springframework.data.repository.query.Param("schoolId") Long schoolId);
}
