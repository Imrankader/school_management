package com.school.app.business.calc;

import com.school.app.business.model.*;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static com.school.app.business.calc.Fixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

class ProjectionCalculatorTest {

    private static CostLine line(Cost c, String amount) {
        return new CostLine(c, bd(amount), false);
    }

    @Test
    void breakEvenIsTheNumberOfSchoolsThatPaysForTheMonthlyCosts() {
        List<CostLine> lines = List.of(line(monthly(1, "s", CostCategory.SERVER, "3780"), "3780"));
        assertThat(ProjectionCalculator.breakEven(lines, bd("18000"))).isEqualTo(3);
    }

    @Test
    void oneTimeCostsAreLeftOutOfBreakEven() {
        Cost once = manual(2, "setup", CostCategory.OTHER, BillingCycle.ONE_TIME, "50000", Currency.INR, LocalDate.of(2026, 12, 1), null, false);
        List<CostLine> lines = List.of(line(monthly(1, "s", CostCategory.SERVER, "3780"), "3780"), line(once, "50000"));
        assertThat(ProjectionCalculator.breakEven(lines, bd("18000"))).isEqualTo(3);
    }

    @Test
    void breakEvenWithoutAnAveragePriceIsUnknownAndWithoutCostsIsZero() {
        List<CostLine> lines = List.of(line(monthly(1, "s", CostCategory.SERVER, "3780"), "3780"));
        assertThat(ProjectionCalculator.breakEven(lines, bd("0"))).isNull();
        assertThat(ProjectionCalculator.breakEven(lines, null)).isNull();
        assertThat(ProjectionCalculator.breakEven(List.of(), bd("18000"))).isEqualTo(0);
    }

    @Test
    void theAverageIsOverCurrentContractsOrTheFirstPlanWhenThereAreNone() {
        Contract a = new Contract(1, "A", bd("18000"), bd("0"), LocalDate.of(2026, 1, 1), null, null);
        Contract b = new Contract(2, "B", bd("32000"), bd("0"), LocalDate.of(2026, 1, 1), null, null);
        assertThat(ProjectionCalculator.averagePrice(List.of(a, b), plans())).isEqualByComparingTo("25000");
        assertThat(ProjectionCalculator.averagePrice(List.of(), plans())).isEqualByComparingTo("18000");
        assertThat(ProjectionCalculator.averagePrice(List.of(), List.of())).isEqualByComparingTo("0");
    }

    @Test
    void aServerCostGrowsWithTheNumberOfServersButADomainDoesNot() {
        List<CostLine> lines = List.of(line(monthly(1, "server", CostCategory.SERVER, "1000"), "1000"),
                line(monthly(2, "domain", CostCategory.DOMAIN, "100"), "100"));
        Projection ten = ProjectionCalculator.project(10, bd("20000"), lines, prices(), settings());
        assertThat(ten.income()).isEqualByComparingTo("200000");
        assertThat(ten.cost()).isEqualByComparingTo("13200");
        assertThat(ten.profit()).isEqualByComparingTo("186800");
        Projection sixty = ProjectionCalculator.project(60, bd("20000"), lines, prices(), settings());
        assertThat(sixty.cost()).isEqualByComparingTo("25200");
        assertThat(sixty.income()).isEqualByComparingTo("1200000");
        assertThat(sixty.profit()).isEqualByComparingTo("1174800");
        assertThat(sixty.schools()).isEqualTo(60);
    }

    @Test
    void supportCostPerSchoolIsAdded() {
        List<CostLine> lines = List.of(line(monthly(2, "domain", CostCategory.DOMAIN, "100"), "100"));
        Projection p = ProjectionCalculator.project(10, bd("20000"), lines, prices(), settings(50));
        assertThat(p.cost()).isEqualByComparingTo("7200");
    }

    @Test
    void anOracleServerIsRecalculatedAtItsBiggerSizeNotMultipliedFromZero() {
        Cost c = oracle(1, new OracleSize(bd("2"), bd("12"), bd("50"), 10, true), LocalDate.of(2026, 12, 1), null);
        List<CostLine> lines = List.of(line(c, "0"));
        assertThat(ProjectionCalculator.project(10, bd("20000"), lines, prices(), settings()).cost()).isEqualByComparingTo("0");
        // 60 schools = 2 servers = 4 OCPU / 24 GB / 100 GB, a 30 day month: 2437.94 a month
        assertThat(ProjectionCalculator.project(60, bd("20000"), lines, prices(), settings()).cost()).isEqualByComparingTo("29255.28");
    }

    @Test
    void aRealBillKeepsItsAmountInTheForecast() {
        CostLine real = new CostLine(monthly(1, "server", CostCategory.SERVER, "9999"), bd("1750"), true);
        assertThat(ProjectionCalculator.project(10, bd("20000"), List.of(real), prices(), settings()).cost())
                .isEqualByComparingTo("21000");
    }

    @Test
    void dollarsAndYearlyCostsAreChangedToAMonthlyRupeeFigure() {
        Cost usd = manual(1, "db", CostCategory.DATABASE, BillingCycle.MONTHLY, "10", Currency.USD, LocalDate.of(2026, 1, 1), null, false);
        Cost yearly = manual(2, "domain", CostCategory.DOMAIN, BillingCycle.YEARLY, "1200", Currency.INR, LocalDate.of(2026, 1, 1), null, false);
        List<CostLine> lines = List.of(line(usd, "930"), line(yearly, "100"));
        assertThat(ProjectionCalculator.project(10, bd("20000"), lines, prices(), settings()).cost())
                .isEqualByComparingTo("12360");
    }
}
