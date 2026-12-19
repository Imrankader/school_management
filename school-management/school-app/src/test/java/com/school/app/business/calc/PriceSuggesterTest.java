package com.school.app.business.calc;

import com.school.app.business.model.Settings;
import org.junit.jupiter.api.Test;

import static com.school.app.business.calc.Fixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

class PriceSuggesterTest {

    @Test
    void thePriceIsTheYearlyCostPlusTheMarginRoundedUpToFiveHundred() {
        // 18,000 / 0.6 = 30,000 exactly; one rupee more goes to the next 500
        assertThat(PriceSuggester.suggest(bd("18000"), settings())).isEqualByComparingTo("30000");
        assertThat(PriceSuggester.suggest(bd("18001"), settings())).isEqualByComparingTo("30500");
    }

    @Test
    void aCheapSchoolGetsACheapPriceAndNoPriceListIsInvolved() {
        assertThat(PriceSuggester.suggest(bd("600"), settings())).isEqualByComparingTo("1000");
    }

    @Test
    void withoutACostThereIsNoPriceToSuggest() {
        assertThat(PriceSuggester.suggest(bd("0"), settings())).isNull();
        assertThat(PriceSuggester.suggest(null, settings())).isNull();
    }

    @Test
    void aMarginOfHundredPercentOrMoreGivesNoPrice() {
        Settings s = settings();
        Settings odd = new Settings(s.usdInrRate(), bd("100"), s.oracleFreeOcpuHours(), s.oracleFreeGbHours(),
                s.oracleFreeDiskGb(), s.schoolsPerServer(), s.supportCostPerSchoolMonth());
        assertThat(PriceSuggester.suggest(bd("18000"), odd)).isNull();
    }
}
