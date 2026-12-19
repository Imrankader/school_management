package com.school.app.business.calc;

import com.school.app.business.model.Settings;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** R9: the yearly price to ask a school: what it really costs a year plus the target margin. No price list is involved. */
public final class PriceSuggester {

    private static final BigDecimal STEP = BigDecimal.valueOf(500);

    private PriceSuggester() { }

    /** Rounded up to the next 500; null when there is no cost to base a price on. */
    public static BigDecimal suggest(BigDecimal yearlyCost, Settings set) {
        if (yearlyCost == null || yearlyCost.signum() <= 0) return null;
        BigDecimal keep = BigDecimal.ONE.subtract(set.targetMarginPercent().divide(BigDecimal.valueOf(100), 10, RoundingMode.HALF_UP));
        if (keep.signum() <= 0) return null;
        return yearlyCost.divide(keep, 10, RoundingMode.HALF_UP)
                .divide(STEP, 0, RoundingMode.CEILING).multiply(STEP).setScale(2, RoundingMode.HALF_UP);
    }
}
