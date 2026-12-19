package com.school.app.business.calc;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class RupeesTest {

    @Test
    void indianGrouping() {
        assertThat(Rupees.format(new BigDecimal("45360"))).isEqualTo("₹45,360");
        assertThat(Rupees.format(new BigDecimal("1234567.5"))).isEqualTo("₹12,34,567.50");
        assertThat(Rupees.format(new BigDecimal("999"))).isEqualTo("₹999");
        assertThat(Rupees.format(new BigDecimal("0"))).isEqualTo("₹0");
        assertThat(Rupees.format(new BigDecimal("100000"))).isEqualTo("₹1,00,000");
        assertThat(Rupees.format(new BigDecimal("-500"))).isEqualTo("-₹500");
        assertThat(Rupees.format(new BigDecimal("2741.52"))).isEqualTo("₹2,741.52");
        assertThat(Rupees.format(new BigDecimal("18000.00"))).isEqualTo("₹18,000");
    }
}
