package com.school.app.business.calc;

import com.school.app.business.model.*;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

import static com.school.app.business.calc.Fixtures.bd;
import static org.assertj.core.api.Assertions.assertThat;

class RevenueCalculatorTest {

    private static Contract contract(String start, String end) {
        return new Contract(7, "A", bd("18000"), bd("3000"), LocalDate.parse(start), end == null ? null : LocalDate.parse(end), null);
    }

    private static Payment pay(PaymentType type, String amount, String date, boolean voided) {
        return new Payment(1L, 7, "A", bd(amount), type, LocalDate.parse(date), null, null, null,
                LocalDateTime.of(2026, 1, 1, 0, 0), voided ? LocalDateTime.of(2026, 1, 2, 0, 0) : null, voided ? "oops" : null);
    }

    @Test
    void theSetupFeeIsEarnedInTheStartMonthOnly() {
        Contract c = contract("2027-01-01", null);
        assertThat(RevenueCalculator.earned(c, YearMonth.of(2027, 1))).isEqualByComparingTo("4500.00");
        assertThat(RevenueCalculator.earned(c, YearMonth.of(2027, 2))).isEqualByComparingTo("1500.00");
        assertThat(RevenueCalculator.earned(c, YearMonth.of(2026, 12))).isEqualByComparingTo("0.00");
    }

    @Test
    void aMidMonthStartEarnsOnlyTheRemainingDays() {
        assertThat(RevenueCalculator.earned(contract("2027-01-17", null), YearMonth.of(2027, 1)))
                .isEqualByComparingTo("3725.81");
    }

    @Test
    void anEndedContractEarnsNothingAfterItsLastDay() {
        Contract c = contract("2026-01-01", "2026-12-31");
        assertThat(RevenueCalculator.earned(c, YearMonth.of(2026, 12))).isEqualByComparingTo("1500.00");
        assertThat(RevenueCalculator.earned(c, YearMonth.of(2027, 1))).isEqualByComparingTo("0.00");
    }

    @Test
    void otherIncomeIsTrainingMigrationAndOtherNotVoided() {
        List<Payment> ps = List.of(
                pay(PaymentType.TRAINING, "2000", "2027-01-05", false),
                pay(PaymentType.MIGRATION, "3000", "2027-01-06", false),
                pay(PaymentType.OTHER, "100", "2027-01-07", false),
                pay(PaymentType.OTHER, "999", "2027-01-08", true),
                pay(PaymentType.SUBSCRIPTION, "18000", "2027-01-09", false),
                pay(PaymentType.TRAINING, "777", "2027-02-01", false));
        assertThat(RevenueCalculator.otherIncome(ps, YearMonth.of(2027, 1))).isEqualByComparingTo("5100");
    }

    @Test
    void receivedIsEveryPaymentInTheMonthNotVoided() {
        List<Payment> ps = List.of(
                pay(PaymentType.SUBSCRIPTION, "18000", "2027-01-09", false),
                pay(PaymentType.TRAINING, "2000", "2027-01-05", false),
                pay(PaymentType.OTHER, "999", "2027-01-08", true),
                pay(PaymentType.SUBSCRIPTION, "5", "2027-02-01", false));
        assertThat(RevenueCalculator.received(ps, YearMonth.of(2027, 1))).isEqualByComparingTo("20000");
        assertThat(RevenueCalculator.received(List.of(), YearMonth.of(2027, 1))).isEqualByComparingTo("0");
    }

    @Test
    void balanceIsWhatIsDueInAdvanceMinusWhatWasPaid() {
        Contract c = contract("2026-01-10", null);
        assertThat(RevenueCalculator.balance(c, List.of(), LocalDate.parse("2026-01-09"))).isEqualByComparingTo("0");
        assertThat(RevenueCalculator.balance(c, List.of(), LocalDate.parse("2026-01-10"))).isEqualByComparingTo("21000");
        assertThat(RevenueCalculator.balance(c, List.of(), LocalDate.parse("2027-01-09"))).isEqualByComparingTo("21000");
        assertThat(RevenueCalculator.balance(c, List.of(), LocalDate.parse("2027-01-10"))).isEqualByComparingTo("39000");
        assertThat(RevenueCalculator.balance(c, List.of(pay(PaymentType.SUBSCRIPTION, "5000", "2026-01-12", false)),
                LocalDate.parse("2026-01-20"))).isEqualByComparingTo("16000");
    }

    @Test
    void trainingVoidedPaymentsAndTheEndDateDoNotChangeWhatIsDue() {
        Contract c = contract("2026-01-10", "2026-12-31");
        List<Payment> ps = List.of(pay(PaymentType.TRAINING, "2000", "2026-02-01", false),
                pay(PaymentType.SUBSCRIPTION, "9000", "2026-02-01", true));
        assertThat(RevenueCalculator.balance(c, ps, LocalDate.parse("2028-06-01"))).isEqualByComparingTo("21000");
    }
}
