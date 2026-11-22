package com.school.fee.repository;

import com.school.fee.entity.Payment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {
    List<Payment> findByFeeIdOrderByPaymentDateDesc(Long feeId);

    /** Payments of one bill saved after the given moment (used to spot an accidental repeat). */
    List<Payment> findByFeeIdAndCreatedAtAfter(Long feeId, LocalDateTime cutoff);
    List<Payment> findByStudentIdOrderByPaymentDateDesc(Long studentId);

    List<Payment> findByStudentIdAndSchoolIdOrderByPaymentDateDesc(Long studentId, Long schoolId);
    Page<Payment> findBySchoolId(Long schoolId, Pageable pageable);

    // Inclusive date range, school-scoped — backs the Recent Payments date filter.
    Page<Payment> findBySchoolIdAndPaymentDateBetween(Long schoolId, LocalDate fromDate, LocalDate toDate, Pageable pageable);

    // Inclusive date range, student- and school-scoped — backs the parent portal's Payment History filter.
    List<Payment> findByStudentIdAndSchoolIdAndPaymentDateBetweenOrderByPaymentDateDesc(
            Long studentId, Long schoolId, LocalDate fromDate, LocalDate toDate);

    /**
     * One payment, but only if it belongs to the school, locked for the rest of the transaction so two admins editing
     * or deleting the same payment are handled one at a time.
     */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select p from Payment p where p.id = :id and p.schoolId = :schoolId")
    java.util.Optional<Payment> findByIdAndSchoolIdForUpdate(
            @org.springframework.data.repository.query.Param("id") Long id,
            @org.springframework.data.repository.query.Param("schoolId") Long schoolId);

    // ---- "back up, then clear all data" (school-wide) ----
    long countBySchoolId(Long schoolId);
    java.util.List<Payment> findBySchoolId(Long schoolId);
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("delete from Payment x where x.schoolId = :schoolId")
    int deleteAllBySchoolId(@org.springframework.data.repository.query.Param("schoolId") Long schoolId);
}
