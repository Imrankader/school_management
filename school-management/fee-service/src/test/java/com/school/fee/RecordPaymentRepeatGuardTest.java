package com.school.fee;

import com.school.common.exception.BadRequestException;
import com.school.fee.entity.Fee;
import com.school.fee.entity.Payment;
import com.school.fee.repository.FeeRepository;
import com.school.fee.repository.PaymentRepository;
import com.school.fee.service.FeeService;
import com.school.fee.service.StudentServiceClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Double-submit protection for recording a payment: the bill row is locked, and an identical payment saved moments ago
 * is refused (a slow connection plus repeated clicks used to record the same payment several times).
 */
class RecordPaymentRepeatGuardTest {

    private static final LocalDate DAY = LocalDate.of(2026, 11, 12);

    private FeeRepository feeRepo;
    private PaymentRepository paymentRepo;
    private FeeService service;
    private Fee fee;

    @BeforeEach
    void setUp() {
        feeRepo = mock(FeeRepository.class);
        paymentRepo = mock(PaymentRepository.class);
        service = new FeeService(feeRepo, paymentRepo, mock(StudentServiceClient.class));
        fee = Fee.builder().id(10L).studentId(7L).schoolId(1L).totalAmount(new BigDecimal("10000"))
                .paidAmount(BigDecimal.ZERO).pendingAmount(new BigDecimal("10000")).build();
        when(feeRepo.findByIdAndSchoolIdForUpdate(10L, 1L)).thenReturn(Optional.of(fee));
        when(paymentRepo.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static Payment payment(String amount, LocalDate date, String method) {
        return Payment.builder().amountPaid(new BigDecimal(amount)).paymentDate(date).paymentMethod(method).build();
    }

    private void earlier(Payment p) {
        p.setCreatedAt(LocalDateTime.now().minusSeconds(3));
        when(paymentRepo.findByFeeIdAndCreatedAtAfter(anyLong(), any(LocalDateTime.class))).thenReturn(List.of(p));
    }

    @Test
    void firstPaymentIsRecordedAndUpdatesTheBill() {
        service.recordPayment(10L, payment("2500", DAY, "ONLINE"), 1L);
        assertEquals(0, new BigDecimal("2500").compareTo(fee.getPaidAmount()));
        assertEquals(0, new BigDecimal("7500").compareTo(fee.getPendingAmount()));
        verify(paymentRepo).save(any(Payment.class));
    }

    @Test
    void identicalPaymentMomentsAgoIsRefusedAndNothingIsSaved() {
        earlier(payment("2500", DAY, "ONLINE"));
        assertThrows(BadRequestException.class, () -> service.recordPayment(10L, payment("2500", DAY, "ONLINE"), 1L));
        verify(paymentRepo, never()).save(any(Payment.class));
        verify(feeRepo, never()).save(any(Fee.class));
        assertEquals(0, BigDecimal.ZERO.compareTo(fee.getPaidAmount()), "the bill must not change");
    }

    @Test
    void sameAmountWithADifferentScaleStillCountsAsTheSamePayment() {
        earlier(payment("2500.00", DAY, "ONLINE"));
        assertThrows(BadRequestException.class, () -> service.recordPayment(10L, payment("2500", DAY, "ONLINE"), 1L));
    }

    @Test
    void aDifferentAmountDateOrMethodIsAccepted() {
        earlier(payment("2500", DAY, "ONLINE"));
        service.recordPayment(10L, payment("1000", DAY, "ONLINE"), 1L);
        service.recordPayment(10L, payment("2500", DAY.minusDays(1), "ONLINE"), 1L);
        service.recordPayment(10L, payment("2500", DAY, "CASH"), 1L);
        verify(paymentRepo, Mockito.times(3)).save(any(Payment.class));
    }

    @Test
    void nothingRecentMeansTheSamePaymentCanBeRecordedAgain() {
        when(paymentRepo.findByFeeIdAndCreatedAtAfter(anyLong(), any(LocalDateTime.class))).thenReturn(List.of());
        service.recordPayment(10L, payment("2500", DAY, "ONLINE"), 1L);
        verify(paymentRepo).save(any(Payment.class));
    }

    @Test
    void theBillRowIsLockedForTheWholeOperation() {
        service.recordPayment(10L, payment("100", DAY, "CASH"), 1L);
        verify(feeRepo).findByIdAndSchoolIdForUpdate(10L, 1L);
        verify(feeRepo, never()).findByIdAndSchoolId(anyLong(), anyLong());
    }
}
