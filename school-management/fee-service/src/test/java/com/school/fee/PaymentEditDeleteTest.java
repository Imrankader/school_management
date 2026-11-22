package com.school.fee;

import com.school.common.exception.BadRequestException;
import com.school.common.exception.ResourceNotFoundException;
import com.school.fee.entity.Fee;
import com.school.common.enums.FeeStatus;
import com.school.fee.entity.Payment;
import com.school.fee.repository.FeeRepository;
import com.school.fee.repository.PaymentRepository;
import com.school.fee.service.FeeService;
import com.school.fee.service.StudentServiceClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * An admin can correct or remove a recorded payment. The bill's paid, pending and status move with it by the
 * difference, only ever inside the admin's own school, and never to an impossible state.
 */
class PaymentEditDeleteTest {

    private static final LocalDate DAY = LocalDate.of(2026, 11, 20);

    private FeeRepository feeRepo;
    private PaymentRepository paymentRepo;
    private FeeService service;
    private Fee fee;
    private Payment payment;

    @BeforeEach
    void setUp() {
        feeRepo = mock(FeeRepository.class);
        paymentRepo = mock(PaymentRepository.class);
        service = new FeeService(feeRepo, paymentRepo, mock(StudentServiceClient.class));

        fee = Fee.builder().id(10L).studentId(7L).schoolId(1L).totalAmount(new BigDecimal("10000"))
                .paidAmount(new BigDecimal("4000")).pendingAmount(new BigDecimal("6000")).status(FeeStatus.PARTIAL).build();
        payment = Payment.builder().id(5L).feeId(10L).studentId(7L).schoolId(1L)
                .amountPaid(new BigDecimal("1500")).paymentDate(DAY.minusDays(3)).paymentMethod("CASH").note("old note").build();

        when(paymentRepo.findByIdAndSchoolIdForUpdate(5L, 1L)).thenReturn(Optional.of(payment));
        when(feeRepo.findByIdAndSchoolIdForUpdate(10L, 1L)).thenReturn(Optional.of(fee));
        when(paymentRepo.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(feeRepo.save(any(Fee.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static Payment change(String amount, LocalDate date, String method, String note) {
        return Payment.builder().amountPaid(amount == null ? null : new BigDecimal(amount))
                .paymentDate(date).paymentMethod(method).note(note).build();
    }

    // ---- edit ----

    @Test
    void editMovesTheBillByTheDifferenceAndSavesTheNewDetails() {
        Payment saved = service.updatePayment(5L, change("2000", DAY, "ONLINE", "receipt 1042"), 1L);

        assertEquals(0, new BigDecimal("2000").compareTo(saved.getAmountPaid()));
        assertEquals(DAY, saved.getPaymentDate());
        assertEquals("ONLINE", saved.getPaymentMethod());
        assertEquals("receipt 1042", saved.getNote());
        assertEquals(0, new BigDecimal("4500").compareTo(fee.getPaidAmount()));
        assertEquals(0, new BigDecimal("5500").compareTo(fee.getPendingAmount()));
        assertEquals(FeeStatus.PARTIAL, fee.getStatus());
    }

    @Test
    void editCanSettleTheBillAndMarkItPaid() {
        fee.setPaidAmount(new BigDecimal("9000"));
        fee.setPendingAmount(new BigDecimal("1000"));

        service.updatePayment(5L, change("2500", DAY, "CASH", null), 1L);

        assertEquals(0, new BigDecimal("10000").compareTo(fee.getPaidAmount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(fee.getPendingAmount()));
        assertEquals(FeeStatus.PAID, fee.getStatus());
    }

    @Test
    void editRefusesAnAmountThatWouldOverpayTheBill() {
        assertThrows(BadRequestException.class, () -> service.updatePayment(5L, change("7600", DAY, "CASH", null), 1L));

        verify(paymentRepo, never()).save(any(Payment.class));
        verify(feeRepo, never()).save(any(Fee.class));
        assertEquals(0, new BigDecimal("4000").compareTo(fee.getPaidAmount()));
    }

    @Test
    void editRefusesZeroNegativeOrMissingAmountAndAMissingDate() {
        assertThrows(BadRequestException.class, () -> service.updatePayment(5L, change("0", DAY, "CASH", null), 1L));
        assertThrows(BadRequestException.class, () -> service.updatePayment(5L, change("-5", DAY, "CASH", null), 1L));
        assertThrows(BadRequestException.class, () -> service.updatePayment(5L, change(null, DAY, "CASH", null), 1L));
        assertThrows(BadRequestException.class, () -> service.updatePayment(5L, change("100", null, "CASH", null), 1L));
        verify(feeRepo, never()).save(any(Fee.class));
    }

    @Test
    void editKeepsTheExistingMethodWhenNoneIsSent() {
        Payment saved = service.updatePayment(5L, change("1500", DAY, " ", "x"), 1L);

        assertEquals("CASH", saved.getPaymentMethod());
    }

    @Test
    void editOfAnotherSchoolsPaymentIsNotFound() {
        when(paymentRepo.findByIdAndSchoolIdForUpdate(5L, 2L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.updatePayment(5L, change("100", DAY, "CASH", null), 2L));
        verify(feeRepo, never()).save(any(Fee.class));
    }

    // ---- delete ----

    @Test
    void deleteGivesTheMoneyBackToTheBill() {
        service.deletePayment(5L, 1L);

        verify(paymentRepo).delete(payment);
        assertEquals(0, new BigDecimal("2500").compareTo(fee.getPaidAmount()));
        assertEquals(0, new BigDecimal("7500").compareTo(fee.getPendingAmount()));
        assertEquals(FeeStatus.PARTIAL, fee.getStatus());
    }

    @Test
    void deletingTheOnlyPaymentMakesTheBillPendingAgain() {
        fee.setPaidAmount(new BigDecimal("1500"));
        fee.setPendingAmount(new BigDecimal("8500"));

        service.deletePayment(5L, 1L);

        assertEquals(0, BigDecimal.ZERO.compareTo(fee.getPaidAmount()));
        assertEquals(0, new BigDecimal("10000").compareTo(fee.getPendingAmount()));
        assertEquals(FeeStatus.PENDING, fee.getStatus());
    }

    @Test
    void deleteNeverLeavesAnegativePaidAmount() {
        fee.setPaidAmount(new BigDecimal("1000")); // inconsistent older data: less paid than this payment
        fee.setPendingAmount(new BigDecimal("9000"));

        service.deletePayment(5L, 1L);

        assertEquals(0, BigDecimal.ZERO.compareTo(fee.getPaidAmount()));
        assertEquals(0, new BigDecimal("10000").compareTo(fee.getPendingAmount()));
    }

    @Test
    void deleteOfAMissingOrForeignPaymentIsNotFound() {
        when(paymentRepo.findByIdAndSchoolIdForUpdate(99L, 1L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.deletePayment(99L, 1L));
        verify(paymentRepo, never()).delete(any(Payment.class));
        verify(feeRepo, never()).save(any(Fee.class));
    }
}
