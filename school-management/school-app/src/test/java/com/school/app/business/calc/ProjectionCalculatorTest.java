package com.school.app.business.calc;

import com.school.app.business.model.*;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static com.school.app.business.calc.Fixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

class ProjectionCalculatorTest {

    private static final YearMonth DEC = YearMonth.of(2026, 12);

    private static CostLine line(Cost c, String amount) {
        return new CostLine(c, bd(amount), false);
    }

    @Test
    void breakEvenIsTheNumberOfSchoolsThatPaysForAYear() {
        // 3,780 a month = 45,360 a year; at 18,000 a school that is 2.52
        assertThat(ProjectionCalculator.breakEven(bd("45360"), bd("18000"))).isEqualTo(3);
        assertThat(ProjectionCalculator.breakEven(bd("36000"), bd("18000"))).isEqualTo(2);
    }

    @Test
    void breakEvenWithoutAnAveragePriceIsUnknownAndWithoutCostsIsZero() {
        assertThat(ProjectionCalculator.breakEven(bd("45360"), bd("0"))).isNull();
        assertThat(ProjectionCalculator.breakEven(bd("45360"), null)).isNull();
        assertThat(ProjectionCalculator.breakEven(bd("0"), bd("18000"))).isEqualTo(0);
    }

    @Test
    void aOneTimeCostIsNotCountedTwelveTimesAYear() {
        Cost once = manual(2, "logo", CostCategory.OTHER, BillingCycle.ONE_TIME, "2500", Currency.INR, LocalDate.of(2026, 12, 5), null, false);
        List<CostLine> lines = List.of(line(monthly(1, "s", CostCategory.SERVER, "1000"), "1000"), line(once, "2500"));
        assertThat(ProjectionCalculator.yearlyCost(lines, DEC, prices(), settings())).isEqualByComparingTo("12000");
    }

    @Test
    void aCostThatStartedMidMonthCountsForAFullYear() {
        Cost c = manual(1, "s", CostCategory.SERVER, BillingCycle.MONTHLY, "3100", Currency.INR, LocalDate.of(2026, 12, 22), null, false);
        assertThat(ProjectionCalculator.yearlyCost(List.of(line(c, "1000")), DEC, prices(), settings())).isEqualByComparingTo("37200");
    }

    @Test
    void inTheMonthOfAMoveOnlyTheServerThatStaysIsCounted() {
        Cost old = manual(1, "AWS", CostCategory.SERVER, BillingCycle.MONTHLY, "3100", Currency.INR, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 15), false);
        Cost now = manual(2, "New", CostCategory.SERVER, BillingCycle.MONTHLY, "1000", Currency.INR, LocalDate.of(2026, 12, 16), null, false);
        List<CostLine> lines = List.of(line(old, "1500"), line(now, "516.13"));
        assertThat(ProjectionCalculator.yearlyCost(lines, DEC, prices(), settings())).isEqualByComparingTo("12000");
        assertThat(ProjectionCalculator.project(10, bd("20000"), lines, DEC, prices(), settings()).cost()).isEqualByComparingTo("12000");
        // ending on the last day of the month still means a whole month was paid
        Cost lastDay = manual(3, "s", CostCategory.SERVER, BillingCycle.MONTHLY, "1000", Currency.INR, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), false);
        assertThat(ProjectionCalculator.yearlyCost(List.of(line(lastDay, "1000")), DEC, prices(), settings())).isEqualByComparingTo("12000");
    }

    @Test
    void theAverageIsOverAgreedPricesOrOverSuggestedOnesWhenNothingIsAgreed() {
        Contract a = new Contract(1, "A", bd("18000"), bd("0"), LocalDate.of(2026, 1, 1), null, null);
        Contract b = new Contract(2, "B", bd("32000"), bd("0"), LocalDate.of(2026, 1, 1), null, null);
        assertThat(ProjectionCalculator.averagePrice(List.of(a, b), List.of(bd("1")))).isEqualByComparingTo("25000");
        assertThat(ProjectionCalculator.averagePrice(List.of(), List.of(bd("10000"), bd("25000")))).isEqualByComparingTo("17500");
        assertThat(ProjectionCalculator.averagePrice(List.of(), List.of())).isNull();
    }

    @Test
    void aServerCostGrowsWithTheNumberOfServersButADomainDoesNot() {
        List<CostLine> lines = List.of(line(monthly(1, "server", CostCategory.SERVER, "1000"), "1000"),
                line(monthly(2, "domain", CostCategory.DOMAIN, "100"), "100"));
        Projection ten = ProjectionCalculator.project(10, bd("20000"), lines, DEC, prices(), settings());
        assertThat(ten.income()).isEqualByComparingTo("200000");
        assertThat(ten.cost()).isEqualByComparingTo("13200");
        assertThat(ten.profit()).isEqualByComparingTo("186800");
        Projection sixty = ProjectionCalculator.project(60, bd("20000"), lines, DEC, prices(), settings());
        assertThat(sixty.cost()).isEqualByComparingTo("25200");
        assertThat(sixty.income()).isEqualByComparingTo("1200000");
        assertThat(sixty.profit()).isEqualByComparingTo("1174800");
        assertThat(sixty.schools()).isEqualTo(60);
    }

    @Test
    void supportCostPerSchoolIsAdded() {
        List<CostLine> lines = List.of(line(monthly(2, "domain", CostCategory.DOMAIN, "100"), "100"));
        Projection p = ProjectionCalculator.project(10, bd("20000"), lines, DEC, prices(), settings(50));
        assertThat(p.cost()).isEqualByComparingTo("7200");
    }

    @Test
    void anOracleServerIsRecalculatedAtItsBiggerSizeNotMultipliedFromZero() {
        Cost c = oracle(1, new OracleSize(bd("2"), bd("12"), bd("50"), 10, true), LocalDate.of(2026, 12, 1), null);
        List<CostLine> lines = List.of(line(c, "0"));
        assertThat(ProjectionCalculator.project(10, bd("20000"), lines, DEC, prices(), settings()).cost()).isEqualByComparingTo("0");
        // 60 schools = 2 servers = 4 OCPU / 24 GB / 100 GB, a 30 day month: 2437.94 a month
        assertThat(ProjectionCalculator.project(60, bd("20000"), lines, DEC, prices(), settings()).cost()).isEqualByComparingTo("29255.28");
    }

    @Test
    void aRealBillKeepsItsAmountInTheForecast() {
        CostLine real = new CostLine(monthly(1, "server", CostCategory.SERVER, "9999"), bd("1750"), true);
        assertThat(ProjectionCalculator.project(10, bd("20000"), List.of(real), DEC, prices(), settings()).cost())
                .isEqualByComparingTo("21000");
    }

    @Test
    void dollarsAndYearlyCostsAreChangedToAMonthlyRupeeFigure() {
        Cost usd = manual(1, "db", CostCategory.DATABASE, BillingCycle.MONTHLY, "10", Currency.USD, LocalDate.of(2026, 1, 1), null, false);
        Cost yearly = manual(2, "domain", CostCategory.DOMAIN, BillingCycle.YEARLY, "1200", Currency.INR, LocalDate.of(2026, 1, 1), null, false);
        List<CostLine> lines = List.of(line(usd, "930"), line(yearly, "100"));
        assertThat(ProjectionCalculator.project(10, bd("20000"), lines, DEC, prices(), settings()).cost())
                .isEqualByComparingTo("12360");
    }
}
