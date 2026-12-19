package com.school.app.business.calc;

import com.school.app.business.model.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static com.school.app.business.calc.Fixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

class CostSharerTest {

    private static CostLine line(CostCategory cat, String amount) {
        return new CostLine(monthly(1, "c", cat, amount), bd(amount), false);
    }

    private static BigDecimal sum(Map<Long, BigDecimal> m) {
        return m.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void anAwkwardAmountStillAddsUpToThePaisa() {
        Map<Long, BigDecimal> s = CostSharer.share(List.of(line(CostCategory.SERVER, "100")),
                List.of(school(1, 10, 0, 5), school(2, 10, 0, 5), school(3, 10, 0, 5)));
        assertThat(sum(s)).isEqualByComparingTo("100.00");
        assertThat(s.values()).extracting(v -> v.setScale(2).toPlainString())
                .containsExactlyInAnyOrder("33.33", "33.33", "33.34");
    }

    @Test
    void serverIsSharedByRequestsAndDatabaseByDataSize() {
        List<SchoolFacts> schools = List.of(school(1, 300, 1000, 5), school(2, 100, 2000, 5), school(3, 0, 0, 5));
        Map<Long, BigDecimal> server = CostSharer.share(List.of(line(CostCategory.SERVER, "400")), schools);
        assertThat(server.get(1L)).isEqualByComparingTo("300");
        assertThat(server.get(2L)).isEqualByComparingTo("100");
        assertThat(server.get(3L)).isEqualByComparingTo("0");
        Map<Long, BigDecimal> db = CostSharer.share(List.of(line(CostCategory.DATABASE, "300")), schools);
        assertThat(db.get(1L)).isEqualByComparingTo("100");
        assertThat(db.get(2L)).isEqualByComparingTo("200");
        assertThat(db.get(3L)).isEqualByComparingTo("0");
    }

    @Test
    void websiteFollowsRequestsAndTheRestIsEqual() {
        List<SchoolFacts> schools = List.of(school(1, 300, 0, 5), school(2, 100, 0, 5));
        assertThat(CostSharer.share(List.of(line(CostCategory.WEBSITE, "400")), schools).get(1L)).isEqualByComparingTo("300");
        assertThat(CostSharer.share(List.of(line(CostCategory.DOMAIN, "400")), schools).get(1L)).isEqualByComparingTo("200");
        assertThat(CostSharer.share(List.of(line(CostCategory.SUPPORT, "400")), schools).get(2L)).isEqualByComparingTo("200");
    }

    @Test
    void aYearlyCostIsSharedByStudentsWhateverTheUse() {
        List<SchoolFacts> schools = List.of(school(1, 0, 0, 300), school(2, 9000, 50, 800), school(3, 1, 0, 1400));
        Map<Long, BigDecimal> s = CostSharer.byStudents(bd("25000"), schools);
        assertThat(s.get(1L)).isEqualByComparingTo("3000");
        assertThat(s.get(2L)).isEqualByComparingTo("8000");
        assertThat(s.get(3L)).isEqualByComparingTo("14000");
        assertThat(sum(CostSharer.byStudents(bd("100"), List.of(school(1, 0, 0, 1), school(2, 0, 0, 1), school(3, 0, 0, 1)))))
                .isEqualByComparingTo("100");
        assertThat(CostSharer.byStudents(bd("100"), List.of(school(1, 5, 5, 0))).get(1L)).isEqualByComparingTo("0");
        assertThat(CostSharer.byStudents(bd("100"), List.of())).isEmpty();
    }

    @Test
    void whenNobodyUsedTheAppItFallsBackToStudentsThenToEqual() {
        Map<Long, BigDecimal> byStudents = CostSharer.share(List.of(line(CostCategory.SERVER, "400")),
                List.of(school(1, 0, 0, 30), school(2, 0, 0, 10)));
        assertThat(byStudents.get(1L)).isEqualByComparingTo("300");
        assertThat(byStudents.get(2L)).isEqualByComparingTo("100");
        Map<Long, BigDecimal> equal = CostSharer.share(List.of(line(CostCategory.SERVER, "400")),
                List.of(school(1, 0, 0, 0), school(2, 0, 0, 0)));
        assertThat(equal.get(1L)).isEqualByComparingTo("200");
    }

    @Test
    void noSchoolsGivesAnEmptyMapAndNoLinesGiveZeros() {
        assertThat(CostSharer.share(List.of(line(CostCategory.SERVER, "400")), List.of())).isEmpty();
        Map<Long, BigDecimal> s = CostSharer.share(List.of(), List.of(school(1, 5, 5, 5)));
        assertThat(s.get(1L)).isEqualByComparingTo("0");
    }

    @Test
    void manyLinesAndSchoolsStillAddUpExactly() {
        List<CostLine> lines = List.of(line(CostCategory.SERVER, "1234.57"), line(CostCategory.DATABASE, "999.99"),
                line(CostCategory.DOMAIN, "0.01"), line(CostCategory.OTHER, "77.77"));
        List<SchoolFacts> schools = List.of(school(1, 7, 13, 1), school(2, 11, 17, 2), school(3, 19, 23, 3),
                school(4, 29, 31, 4), school(5, 1, 3, 5), school(6, 2, 5, 6), school(7, 3, 7, 7));
        assertThat(sum(CostSharer.share(lines, schools))).isEqualByComparingTo("2312.34");
    }
}
