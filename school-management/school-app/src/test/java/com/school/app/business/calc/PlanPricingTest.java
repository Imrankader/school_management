package com.school.app.business.calc;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.school.app.business.calc.Fixtures.plans;
import static org.assertj.core.api.Assertions.assertThat;

class PlanPricingTest {

    @Test
    void pricesFromThePriceList() {
        assertThat(PlanPricing.priceFor(plans(), 0)).isEqualByComparingTo("18000");
        assertThat(PlanPricing.priceFor(plans(), 300)).isEqualByComparingTo("18000");
        assertThat(PlanPricing.priceFor(plans(), 301)).isEqualByComparingTo("32000");
        assertThat(PlanPricing.priceFor(plans(), 700)).isEqualByComparingTo("32000");
        assertThat(PlanPricing.priceFor(plans(), 701)).isEqualByComparingTo("58000");
        assertThat(PlanPricing.priceFor(plans(), 1200)).isEqualByComparingTo("58000");
        assertThat(PlanPricing.priceFor(plans(), 1201)).isEqualByComparingTo("58040");
        assertThat(PlanPricing.priceFor(plans(), 1500)).isEqualByComparingTo("70000");
    }

    @Test
    void anEmptyPriceListGivesZeroNotAnError() {
        assertThat(PlanPricing.priceFor(List.of(), 500)).isEqualByComparingTo("0");
    }
}
