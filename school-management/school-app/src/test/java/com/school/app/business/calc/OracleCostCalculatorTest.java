package com.school.app.business.calc;

import com.school.app.business.model.OracleSize;
import org.junit.jupiter.api.Test;

import static com.school.app.business.calc.Fixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

class OracleCostCalculatorTest {

    private static OracleSize size(String ocpu, String mem, String disk, boolean free) {
        return new OracleSize(bd(ocpu), bd(mem), bd(disk), 10, free);
    }

    @Test
    void fullPriceForAThirtyOneDayMonth() {
        assertThat(OracleCostCalculator.cost(size("2", "12", "50", false), 31, 31, prices(), settings()))
                .isEqualByComparingTo("2826.31");
    }

    @Test
    void fullPriceForAThirtyDayMonth() {
        assertThat(OracleCostCalculator.cost(size("2", "12", "50", false), 30, 30, prices(), settings()))
                .isEqualByComparingTo("2741.52");
    }

    @Test
    void theFreeAllowanceCoversTwoOcpuTwelveGbAndFiftyGb() {
        assertThat(OracleCostCalculator.cost(size("2", "12", "50", true), 31, 31, prices(), settings()))
                .isEqualByComparingTo("0.00");
    }

    @Test
    void aBiggerServerPaysOnlyWhatIsAboveTheAllowance() {
        assertThat(OracleCostCalculator.cost(size("4", "24", "250", true), 31, 31, prices(), settings()))
                .isEqualByComparingTo("2805.11");
    }

    @Test
    void halfAMonthPaysHalfTheHoursAndHalfTheDisk() {
        assertThat(OracleCostCalculator.cost(size("2", "12", "50", false), 15, 30, prices(), settings()))
                .isEqualByComparingTo("1370.76");
    }

    @Test
    void noActiveDaysCostNothing() {
        assertThat(OracleCostCalculator.cost(size("2", "12", "50", false), 0, 31, prices(), settings()))
                .isEqualByComparingTo("0.00");
    }
}
