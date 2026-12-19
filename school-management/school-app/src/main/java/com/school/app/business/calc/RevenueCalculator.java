package com.school.app.business.calc;

import com.school.app.business.model.Contract;
import com.school.app.business.model.Payment;
import com.school.app.business.model.PaymentType;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.Period;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;

/** R2, R3 and R10: what was earned, what was received, and what is still owed. */
public final class RevenueCalculator {

    private static final Set<PaymentType> OTHER_INCOME = Set.of(PaymentType.TRAINING, PaymentType.MIGRATION, PaymentType.OTHER);
    private static final Set<PaymentType> TOWARDS_CONTRACT = Set.of(PaymentType.SUBSCRIPTION, PaymentType.SETUP);

    private RevenueCalculator() { }

    /** The school's subscription for the days of the month it was running, plus the setup fee in its first month. */
    public static BigDecimal earned(Contract c, YearMonth month) {
        int days = Days.active(c.startDate(), c.endDate(), month);
        BigDecimal subscription = BigDecimal.ZERO;
        if (days > 0) {
            subscription = c.agreedAnnualPrice().divide(BigDecimal.valueOf(12), 10, RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(days))
                    .divide(BigDecimal.valueOf(month.lengthOfMonth()), 10, RoundingMode.HALF_UP);
        }
        BigDecimal setup = YearMonth.from(c.startDate()).equals(month) ? c.setupFee() : BigDecimal.ZERO;
        return subscription.add(setup).setScale(2, RoundingMode.HALF_UP);
    }

    /** Training, migration and other payments dated in the month, not voided. */
    public static BigDecimal otherIncome(List<Payment> payments, YearMonth month) {
        return sum(payments.stream().filter(p -> inMonth(p, month) && OTHER_INCOME.contains(p.type())).toList());
    }

    /** Every payment dated in the month, not voided. */
    public static BigDecimal received(List<Payment> payments, YearMonth month) {
        return sum(payments.stream().filter(p -> inMonth(p, month)).toList());
    }

    /**
     * What the school still has to pay: setup fee plus the yearly fee for each year started (due in advance), less
     * subscription and setup payments that were not voided. Negative when the school paid ahead.
     */
    public static BigDecimal balance(Contract c, List<Payment> ofSchool, LocalDate today) {
        BigDecimal due = BigDecimal.ZERO;
        if (!today.isBefore(c.startDate())) {
            LocalDate until = (c.endDate() != null && c.endDate().isBefore(today)) ? c.endDate() : today;
            int fullYears = until.isBefore(c.startDate()) ? 0 : Period.between(c.startDate(), until).getYears();
            due = c.setupFee().add(c.agreedAnnualPrice().multiply(BigDecimal.valueOf(1L + fullYears)));
        }
        BigDecimal paid = sum(ofSchool.stream()
                .filter(p -> p.voidedAt() == null && TOWARDS_CONTRACT.contains(p.type())).toList());
        return due.subtract(paid).setScale(2, RoundingMode.HALF_UP);
    }

    private static boolean inMonth(Payment p, YearMonth month) {
        return p.voidedAt() == null && YearMonth.from(p.paidOn()).equals(month);
    }

    private static BigDecimal sum(List<Payment> payments) {
        return payments.stream().map(Payment::amount).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }
}
