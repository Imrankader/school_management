package com.school.app.business.calc;

import com.school.app.business.model.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;

/** R8 and R12: how many schools pay for the costs, and what N schools would bring. */
public final class ProjectionCalculator {

    private ProjectionCalculator() { }

    /** Average yearly price of the current contracts, or the smallest plan's price when there are none. */
    public static BigDecimal averagePrice(List<Contract> current, List<Plan> plans) {
        if (!current.isEmpty()) {
            BigDecimal sum = current.stream().map(Contract::agreedAnnualPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
            return sum.divide(BigDecimal.valueOf(current.size()), 2, RoundingMode.HALF_UP);
        }
        return plans.stream().min(Comparator.comparingInt(Plan::minStudents))
                .map(p -> p.annualPrice().setScale(2, RoundingMode.HALF_UP)).orElse(BigDecimal.ZERO.setScale(2));
    }

    /** Schools needed so that yearly price covers the recurring monthly costs; null when there is no price to divide by. */
    public static Integer breakEven(List<CostLine> lines, BigDecimal averagePrice) {
        if (averagePrice == null || averagePrice.signum() <= 0) return null;
        BigDecimal monthly = lines.stream().filter(ProjectionCalculator::recurring).map(CostLine::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (monthly.signum() <= 0) return 0;
        return monthly.multiply(BigDecimal.valueOf(12)).divide(averagePrice, 0, RoundingMode.CEILING).intValueExact();
    }

    /** Yearly income, cost and profit for N schools. Server and database costs grow with the number of servers. */
    public static Projection project(int schools, BigDecimal averagePrice, List<CostLine> lines, OraclePrices prices, Settings set) {
        int perServer = Math.max(1, set.schoolsPerServer());
        int servers = Math.max(1, (schools + perServer - 1) / perServer);
        BigDecimal monthly = BigDecimal.ZERO;
        for (CostLine line : lines) {
            if (recurring(line)) monthly = monthly.add(CostCalculator.fullMonth(line, prices, set, servers));
        }
        BigDecimal support = set.supportCostPerSchoolMonth().multiply(BigDecimal.valueOf(schools));
        BigDecimal cost = monthly.add(support).multiply(BigDecimal.valueOf(12)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal income = averagePrice.multiply(BigDecimal.valueOf(schools)).setScale(2, RoundingMode.HALF_UP);
        return new Projection(schools, income, cost, income.subtract(cost));
    }

    private static boolean recurring(CostLine line) {
        return line.cost().billingCycle() != BillingCycle.ONE_TIME;
    }
}
