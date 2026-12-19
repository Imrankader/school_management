package com.school.app.business.calc;

import com.school.app.business.model.Plan;
import com.school.app.business.model.Settings;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** R9: the price to ask a school: the price list, or what the school costs plus the target margin, whichever is higher. */
public final class PriceSuggester {

    private static final BigDecimal STEP = BigDecimal.valueOf(500);

    private PriceSuggester() { }

    public static Suggestion suggest(List<Plan> plans, int students, BigDecimal monthlyShare, Settings set) {
        BigDecimal planPrice = PlanPricing.priceFor(plans, students);
        BigDecimal keep = BigDecimal.ONE.subtract(set.targetMarginPercent().divide(BigDecimal.valueOf(100), 10, RoundingMode.HALF_UP));
        if (keep.signum() <= 0) return new Suggestion(planPrice, false);
        BigDecimal needed = monthlyShare.multiply(BigDecimal.valueOf(12)).divide(keep, 10, RoundingMode.HALF_UP);
        BigDecimal rounded = needed.divide(STEP, 0, RoundingMode.CEILING).multiply(STEP).setScale(2, RoundingMode.HALF_UP);
        return rounded.compareTo(planPrice) > 0 ? new Suggestion(rounded, true) : new Suggestion(planPrice, false);
    }
}
