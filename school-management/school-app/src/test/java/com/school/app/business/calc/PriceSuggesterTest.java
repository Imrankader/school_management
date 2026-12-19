package com.school.app.business.calc;

import com.school.app.business.model.Settings;
import org.junit.jupiter.api.Test;

import static com.school.app.business.calc.Fixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

class PriceSuggesterTest {

    @Test
    void thePlanPriceWinsWhenTheCostIsLow() {
        Suggestion s = PriceSuggester.suggest(plans(), 161, bd("350"), settings());
        assertThat(s.price()).isEqualByComparingTo("18000");
        assertThat(s.fromCosts()).isFalse();
    }

    @Test
    void theCostWinsWhenItIsHigherAndIsRoundedUpToFiveHundred() {
        Suggestion s = PriceSuggester.suggest(plans(), 161, bd("1500"), settings());
        assertThat(s.price()).isEqualByComparingTo("30000");
        assertThat(s.fromCosts()).isTrue();
        assertThat(PriceSuggester.suggest(plans(), 161, bd("1501"), settings()).price()).isEqualByComparingTo("30500");
    }

    @Test
    void aTieKeepsThePlanPrice() {
        // 900 a month = 10800 a year; /0.6 = 18000 exactly
        Suggestion s = PriceSuggester.suggest(plans(), 161, bd("900"), settings());
        assertThat(s.price()).isEqualByComparingTo("18000");
        assertThat(s.fromCosts()).isFalse();
    }

    @Test
    void aMarginOfHundredPercentOrMoreFallsBackToThePlanPrice() {
        Settings s = settings();
        Settings odd = new Settings(s.usdInrRate(), bd("100"), s.oracleFreeOcpuHours(), s.oracleFreeGbHours(),
                s.oracleFreeDiskGb(), s.schoolsPerServer(), s.supportCostPerSchoolMonth());
        assertThat(PriceSuggester.suggest(plans(), 161, bd("1500"), odd).price()).isEqualByComparingTo("18000");
    }
}
