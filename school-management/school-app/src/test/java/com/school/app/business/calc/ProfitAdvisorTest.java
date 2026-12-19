package com.school.app.business.calc;

import com.school.app.business.model.*;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static com.school.app.business.calc.Fixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

class ProfitAdvisorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 19);

    private static CostLine line(Cost c, String amount) {
        return new CostLine(c, bd(amount), false);
    }

    private static AdviceInput input(List<CostLine> lines, String profit, String avg, List<SchoolResult> schools,
                                     int deleted, long deletedBytes) {
        return new AdviceInput(YearMonth.of(2026, 12), TODAY, lines, bd(profit), bd(avg), schools, deleted, deletedBytes,
                prices(), settings());
    }

    private static AdviceInput quiet(List<CostLine> lines) {
        return input(lines, "100", "18000", List.of(), 0, 0);
    }

    private static List<CostLine> oneCost() {
        return List.of(line(monthly(1, "Server", CostCategory.SERVER, "1000"), "1000"));
    }

    private static SchoolResult school(long id, String status, String balance, LocalDate subscriptionEnd) {
        SchoolFacts f = new SchoolFacts(id, "School " + id, true, "PAID", subscriptionEnd, 100, 10, 1, 1, 1000);
        Contract c = "NO_PRICE".equals(status) ? null
                : new Contract(id, "School " + id, bd("18000"), bd("0"), LocalDate.of(2026, 1, 1), null, null);
        // its size makes it cost 24,000 a year when it is the LOSS one, 12,000 otherwise
        return new SchoolResult(f, c, bd("2000"), bd("-500"), bd("LOSS".equals(status) ? "24000" : "12000"), bd(balance),
                bd("LOSS".equals(status) ? "40000" : "20000"), status);
    }

    private static List<String> codes(List<Advice> a) {
        return a.stream().map(Advice::code).toList();
    }

    private static Advice find(List<Advice> a, String code) {
        return a.stream().filter(x -> x.code().equals(code)).findFirst().orElseThrow();
    }

    @Test
    void nothingEnteredGivesNoCostsAdviceAndNoException() {
        List<Advice> a = ProfitAdvisor.advise(input(List.of(), "0", "0", List.of(), 0, 0));
        assertThat(codes(a)).containsExactly("NO_COSTS");
        assertThat(a.get(0).text()).isEqualTo("Enter your hosting costs first. Without them the profit shown here is not real.");
    }

    @Test
    void aQuietMonthGivesNoAdvice() {
        assertThat(ProfitAdvisor.advise(quiet(oneCost()))).isEmpty();
    }

    @Test
    void lossSaysHowManySchoolsWouldCoverIt() {
        List<CostLine> lines = List.of(line(monthly(1, "Server", CostCategory.SERVER, "3780"), "3780"));
        Advice a = find(ProfitAdvisor.advise(input(lines, "-3780", "18000", List.of(), 0, 0)), "LOSS");
        assertThat(a.severity()).isEqualTo("danger");
        assertThat(a.text()).contains("₹3,780").contains("3 more schools").contains("₹18,000");
    }

    @Test
    void lossWithoutAnAveragePriceStillSaysTheLoss() {
        Advice a = find(ProfitAdvisor.advise(input(oneCost(), "-1000", "0", List.of(), 0, 0)), "LOSS");
        assertThat(a.text()).contains("₹1,000").doesNotContain("more school");
    }

    @Test
    void oneSchoolMoreIsSingular() {
        Advice a = find(ProfitAdvisor.advise(input(oneCost(), "-100", "18000", List.of(), 0, 0)), "LOSS");
        assertThat(a.text()).contains("1 more school at");
    }

    @Test
    void schoolsWithoutAPriceSayWhatTheSuggestedPriceWouldBring() {
        List<SchoolResult> s = List.of(school(1, "NO_PRICE", "0", null), school(2, "NO_PRICE", "0", null));
        Advice a = find(ProfitAdvisor.advise(input(oneCost(), "100", "18000", s, 0, 0)), "NO_PRICE");
        assertThat(a.text()).isEqualTo("2 schools use the app without an agreed price. At the suggested price they would bring ₹40,000 a year.");
    }

    @Test
    void withoutASuggestedPriceNoIncomeIsPromised() {
        SchoolResult s = school(1, "NO_PRICE", "0", null);
        SchoolResult unknown = new SchoolResult(s.facts(), null, bd("0"), bd("0"), bd("0"), null, null, "NO_PRICE");
        Advice a = find(ProfitAdvisor.advise(input(List.of(), "0", "0", List.of(unknown), 0, 0)), "NO_PRICE");
        assertThat(a.text()).isEqualTo("1 school uses the app without an agreed price.");
    }

    @Test
    void aLossFromAOneTimeCostDoesNotAskForMoreSchools() {
        Cost once = manual(2, "Logo", CostCategory.OTHER, BillingCycle.ONE_TIME, "2500", Currency.INR, LocalDate.of(2026, 12, 5), null, false);
        List<CostLine> lines = List.of(line(monthly(1, "Server", CostCategory.SERVER, "1000"), "1000"), line(once, "2500"));
        assertThat(find(ProfitAdvisor.advise(input(lines, "-2000", "18000", List.of(), 0, 0)), "LOSS").text())
                .isEqualTo("You are losing ₹2,000 this month because of ₹2,500 of one-time costs. Your regular costs are covered.");
        // 3,500 lost, 2,500 of it once: the 1,000 that comes back every month needs one more school
        assertThat(find(ProfitAdvisor.advise(input(lines, "-3500", "18000", List.of(), 0, 0)), "LOSS").text())
                .isEqualTo("You are losing ₹3,500 this month, ₹2,500 of it one-time costs. 1 more school at ₹18,000 a year would cover the rest.");
    }

    @Test
    void aSchoolWhosePriceCoversItsYearIsNotAskedForMoreAfterOneBadMonth() {
        SchoolResult s = school(1, "LOSS", "0", null);
        SchoolResult fine = new SchoolResult(s.facts(), s.contract(), s.monthlyShare(), s.monthlyProfit(), bd("9000"),
                s.balance(), bd("15000"), "LOSS");
        assertThat(codes(ProfitAdvisor.advise(input(oneCost(), "100", "18000", List.of(fine), 0, 0)))).doesNotContain("SCHOOL_LOSS");
    }

    @Test
    void aSchoolThatCostsMoreThanItPaysIsNamedWithAMinimumPrice() {
        List<SchoolResult> s = List.of(school(1, "LOSS", "0", null));
        Advice a = find(ProfitAdvisor.advise(input(oneCost(), "100", "18000", s, 0, 0)), "SCHOOL_LOSS");
        assertThat(a.text()).isEqualTo("School 1 pays ₹18,000 a year but costs about ₹24,000. Ask for at least ₹40,000 at renewal.");
    }

    @Test
    void anUnpaidBalanceIsNamed() {
        List<SchoolResult> s = List.of(school(1, "PROFIT", "5000", null), school(2, "PROFIT", "0", null));
        List<Advice> a = ProfitAdvisor.advise(input(oneCost(), "100", "18000", s, 0, 0));
        assertThat(a.stream().filter(x -> x.code().equals("OVERDUE")).toList()).hasSize(1);
        assertThat(find(a, "OVERDUE").text()).isEqualTo("School 1 still has to pay ₹5,000.");
    }

    @Test
    void renewalsWithinThirtyDaysAndEndedOnesAreReported() {
        List<SchoolResult> s = List.of(
                school(1, "PROFIT", "0", LocalDate.of(2027, 1, 10)),
                school(2, "PROFIT", "0", LocalDate.of(2026, 12, 1)),
                school(3, "PROFIT", "0", LocalDate.of(2027, 1, 18)),
                school(4, "PROFIT", "0", LocalDate.of(2027, 1, 19)),
                school(5, "PROFIT", "0", null));
        List<Advice> a = ProfitAdvisor.advise(input(oneCost(), "100", "18000", s, 0, 0)).stream()
                .filter(x -> x.code().equals("RENEWAL")).toList();
        assertThat(a).extracting(Advice::text).containsExactly(
                "School 1: the subscription ends on 10 Jan 2027. Agree the renewal now.",
                "School 2: the subscription ended on 1 Dec 2026.",
                "School 3: the subscription ends on 18 Jan 2027. Agree the renewal now.");
    }

    @Test
    void movingToOracleIsSuggestedWhenItWouldBeCheaperEvenAtFullPrice() {
        List<CostLine> lines = List.of(line(monthly(1, "AWS", CostCategory.SERVER, "5000"), "5000"));
        Advice a = find(ProfitAdvisor.advise(quiet(lines)), "ORACLE_SAVES");
        assertThat(a.text()).isEqualTo("Moving to Oracle would save about ₹2,258 a month, even at full price.");
        assertThat(codes(ProfitAdvisor.advise(quiet(List.of(line(monthly(1, "AWS", CostCategory.SERVER, "2000"), "2000"))))))
                .doesNotContain("ORACLE_SAVES");
    }

    @Test
    void noOracleAdviceOnceAnOracleServerIsInUse() {
        Cost o = oracle(2, new OracleSize(bd("2"), bd("12"), bd("50"), 10, true), LocalDate.of(2026, 12, 1), null);
        List<CostLine> lines = List.of(line(monthly(1, "Neon", CostCategory.DATABASE, "5000"), "5000"), line(o, "0"));
        assertThat(codes(ProfitAdvisor.advise(quiet(lines)))).doesNotContain("ORACLE_SAVES");
    }

    @Test
    void creditsAreMentioned() {
        Cost c = manual(1, "AWS", CostCategory.SERVER, BillingCycle.MONTHLY, "2400", Currency.INR, LocalDate.of(2026, 1, 1), null, true);
        Advice a = find(ProfitAdvisor.advise(quiet(List.of(line(c, "2400")))), "CREDITS");
        assertThat(a.text()).isEqualTo("₹2,400 a month is paid by free credits now. You will have to pay it when they run out.");
    }

    @Test
    void oneCostOverSixtyPercentIsPointedOutButNotWhenThereIsOnlyOne() {
        List<CostLine> two = List.of(line(monthly(1, "Server", CostCategory.SERVER, "7000"), "7000"),
                line(monthly(2, "Domain", CostCategory.DOMAIN, "3000"), "3000"));
        assertThat(find(ProfitAdvisor.advise(quiet(two)), "BIG_COST").text())
                .isEqualTo("Server is 70% of your costs. Look there first when you want to save.");
        assertThat(codes(ProfitAdvisor.advise(quiet(oneCost())))).doesNotContain("BIG_COST");
        List<CostLine> even = List.of(line(monthly(1, "A", CostCategory.SERVER, "5000"), "5000"),
                line(monthly(2, "B", CostCategory.DOMAIN, "5000"), "5000"));
        assertThat(codes(ProfitAdvisor.advise(quiet(even)))).doesNotContain("BIG_COST");
    }

    @Test
    void dataOfDeletedSchoolsIsReported() {
        Advice a = find(ProfitAdvisor.advise(input(oneCost(), "100", "18000", List.of(), 8, 7_864_320L)), "OLD_DATA");
        assertThat(a.text()).isEqualTo("8 deleted schools still have data in the database (7.5 MB).");
        assertThat(find(ProfitAdvisor.advise(input(oneCost(), "100", "18000", List.of(), 1, 2048L)), "OLD_DATA").text())
                .isEqualTo("1 deleted school still has data in the database (2.0 KB).");
    }

    @Test
    void theOrderFollowsTheSpecAndTheMildOnesComeLast() {
        Cost credit = manual(1, "AWS", CostCategory.SERVER, BillingCycle.MONTHLY, "8000", Currency.INR, LocalDate.of(2026, 1, 1), null, true);
        Cost small = monthly(2, "Domain", CostCategory.DOMAIN, "1000");
        List<SchoolResult> schools = List.of(school(1, "NO_PRICE", "0", null), school(2, "LOSS", "5000", LocalDate.of(2027, 1, 5)));
        List<Advice> a = ProfitAdvisor.advise(input(List.of(line(credit, "8000"), line(small, "1000")), "-9000", "18000", schools, 3, 5_000_000L));
        assertThat(codes(a)).containsExactly("LOSS", "NO_PRICE", "SCHOOL_LOSS", "OVERDUE", "RENEWAL", "ORACLE_SAVES",
                "CREDITS", "BIG_COST", "OLD_DATA");
        assertThat(a).extracting(Advice::page).doesNotContainNull();
    }

    @Test
    void inactiveSchoolsAreIgnored() {
        SchoolResult s = school(1, "NO_PRICE", "0", null);
        SchoolFacts f = s.facts();
        SchoolResult inactive = new SchoolResult(new SchoolFacts(f.id(), f.name(), false, f.planType(), f.subscriptionEnd(),
                f.students(), f.requests(), f.logins(), f.activeUsers(), f.dataBytes()), s.contract(), s.monthlyShare(),
                s.monthlyProfit(), s.yearlyCost(), s.balance(), s.suggestedPrice(), s.status());
        assertThat(codes(ProfitAdvisor.advise(input(oneCost(), "100", "18000", List.of(inactive), 0, 0)))).isEmpty();
    }
}
