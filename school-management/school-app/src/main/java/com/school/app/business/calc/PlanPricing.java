package com.school.app.business.calc;

import com.school.app.business.model.Plan;

import java.math.BigDecimal;
import java.util.List;

/** R1: the yearly price list price for a number of students. */
public final class PlanPricing {

    private PlanPricing() { }

    public static BigDecimal priceFor(List<Plan> plans, int students) {
        Plan chosen = null;
        for (Plan p : plans) {
            boolean inside = students >= p.minStudents() && (p.maxStudents() == null || students <= p.maxStudents());
            if (inside) {
                chosen = p;
                break;
            }
        }
        if (chosen == null) { // a gap in the list: use the highest plan that starts below this size
            for (Plan p : plans) {
                if (p.minStudents() <= students && (chosen == null || p.minStudents() > chosen.minStudents())) chosen = p;
            }
        }
        if (chosen == null) return BigDecimal.ZERO.setScale(2);
        int above = Math.max(0, students - (chosen.minStudents() - 1));
        return chosen.annualPrice().add(chosen.extraPerStudent().multiply(BigDecimal.valueOf(above)))
                .setScale(2, java.math.RoundingMode.HALF_UP);
    }
}
