package com.school.app.business.calc;

import com.school.app.business.model.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static com.school.app.business.calc.Fixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

class CostCalculatorTest {

    private static final YearMonth JAN = YearMonth.of(2027, 1);

    private static List<CostLine> lines(List<Cost> costs, List<Bill> bills) {
        return CostCalculator.lines(costs, bills, JAN, prices(), settings());
    }

    private static BigDecimal total(List<CostLine> lines) {
        return lines.stream().map(CostLine::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void aCostThatEndsMidMonthIsCountedForItsActiveDaysOnly() {
        Cost c = manual(1, "Old server", CostCategory.SERVER, BillingCycle.MONTHLY, "2400", Currency.INR,
                LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 15), false);
        assertThat(total(lines(List.of(c), List.of()))).isEqualByComparingTo("1161.29");
    }

    @Test
    void hostingMoveInTheMiddleOfAMonthIsNotCountedTwice() {
        Cost oldHost = manual(1, "Old", CostCategory.SERVER, BillingCycle.MONTHLY, "3100", Currency.INR,
                LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 15), false);
        Cost newHost = manual(2, "New", CostCategory.SERVER, BillingCycle.MONTHLY, "3100", Currency.INR,
                LocalDate.of(2027, 1, 16), null, false);
        assertThat(total(lines(List.of(oldHost, newHost), List.of()))).isEqualByComparingTo("3100.00");
    }

    @Test
    void dollarsAreChangedAtTheSettingsRate() {
        Cost c = manual(1, "Neon", CostCategory.DATABASE, BillingCycle.MONTHLY, "10", Currency.USD,
                LocalDate.of(2026, 1, 1), null, false);
        assertThat(total(lines(List.of(c), List.of()))).isEqualByComparingTo("930.00");
    }

    @Test
    void yearlyCostsAreOneTwelfthPerMonth() {
        Cost c = manual(1, "Domain", CostCategory.DOMAIN, BillingCycle.YEARLY, "1200", Currency.INR,
                LocalDate.of(2026, 1, 1), null, false);
        assertThat(total(lines(List.of(c), List.of()))).isEqualByComparingTo("100.00");
    }

    @Test
    void aOneTimeCostIsOnlyInTheMonthItStarts() {
        Cost c = manual(1, "Setup", CostCategory.OTHER, BillingCycle.ONE_TIME, "500", Currency.INR,
                LocalDate.of(2027, 1, 20), null, false);
        assertThat(total(lines(List.of(c), List.of()))).isEqualByComparingTo("500");
        assertThat(CostCalculator.lines(List.of(c), List.of(), YearMonth.of(2027, 2), prices(), settings())).isEmpty();
        assertThat(CostCalculator.lines(List.of(c), List.of(), YearMonth.of(2026, 12), prices(), settings())).isEmpty();
    }

    @Test
    void aRealBillReplacesTheEstimate() {
        Cost c = monthly(1, "Server", CostCategory.SERVER, "2000");
        List<CostLine> l = lines(List.of(c), List.of(new Bill(1, JAN, bd("1750"), Currency.INR, null)));
        assertThat(l).hasSize(1);
        assertThat(l.get(0).amount()).isEqualByComparingTo("1750");
        assertThat(l.get(0).realBill()).isTrue();
        assertThat(lines(List.of(c), List.of()).get(0).realBill()).isFalse();
    }

    @Test
    void aRealBillStillCountsOutsideTheActiveDaysAndInDollars() {
        Cost c = manual(1, "Ended", CostCategory.SERVER, BillingCycle.MONTHLY, "2000", Currency.INR,
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), false);
        List<CostLine> l = lines(List.of(c), List.of(new Bill(1, JAN, bd("10"), Currency.USD, "last invoice")));
        assertThat(total(l)).isEqualByComparingTo("930.00");
    }

    @Test
    void aCostThatIsNotActiveInTheMonthGivesNoLine() {
        Cost future = manual(1, "Later", CostCategory.SERVER, BillingCycle.MONTHLY, "100", Currency.INR,
                LocalDate.of(2027, 2, 1), null, false);
        Cost past = manual(2, "Gone", CostCategory.SERVER, BillingCycle.MONTHLY, "100", Currency.INR,
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), false);
        assertThat(lines(List.of(future, past), List.of())).isEmpty();
    }

    @Test
    void anActiveCostThatCostsNothingStillGivesALine() {
        Cost free = oracle(1, new OracleSize(bd("2"), bd("12"), bd("50"), 10, true), LocalDate.of(2026, 12, 1), null);
        List<CostLine> l = lines(List.of(free), List.of());
        assertThat(l).hasSize(1);
        assertThat(l.get(0).amount()).isEqualByComparingTo("0");
    }

    @Test
    void oracleCostsUseThePriceList() {
        Cost c = oracle(1, new OracleSize(bd("2"), bd("12"), bd("50"), 10, false), LocalDate.of(2026, 12, 1), null);
        assertThat(total(lines(List.of(c), List.of()))).isEqualByComparingTo("2826.31");
    }

    @Test
    void oracleStartedMidMonthPaysForTheRemainingDays() {
        Cost c = oracle(1, new OracleSize(bd("2"), bd("12"), bd("50"), 10, false), LocalDate.of(2027, 1, 16), null);
        // 16 days of 31: 2*384*0.9298 + 12*384*0.13947 + 197.5825*16/31 = 714.0864 + 642.67776 + 101.97806
        assertThat(total(lines(List.of(c), List.of()))).isEqualByComparingTo("1458.74");
    }
}
