package com.school.app.business.calc;

import com.school.app.business.model.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.List;

/** R8 and R12: how many schools pay for the costs, and what N schools would bring. */
public final class ProjectionCalculator {

    private ProjectionCalculator() { }

    /** Average yearly price of the current contracts; without any, of the suggested prices; null when neither exists. */
    public static BigDecimal averagePrice(List<Contract> current, List<BigDecimal> suggested) {
        List<BigDecimal> prices = current.isEmpty() ? suggested : current.stream().map(Contract::agreedAnnualPrice).toList();
        if (prices.isEmpty()) return null;
        return prices.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(prices.size()), 2, RoundingMode.HALF_UP);
    }

    /**
     * What a normal year costs: every regular cost that is still running at the end of the month, as twelve whole months.
     * One-time costs are left out, and so is a cost that ended during the month (its replacement is counted instead).
     */
    public static BigDecimal yearlyCost(List<CostLine> lines, YearMonth month, OraclePrices prices, Settings set) {
        return monthlyCost(lines, month, prices, set, 1).multiply(BigDecimal.valueOf(12)).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal monthlyCost(List<CostLine> lines, YearMonth month, OraclePrices prices, Settings set, int servers) {
        BigDecimal monthly = BigDecimal.ZERO;
        for (CostLine line : lines) {
            Cost c = line.cost();
            boolean stays = c.endDate() == null || !c.endDate().isBefore(month.atEndOfMonth());
            if (c.billingCycle() != BillingCycle.ONE_TIME && stays) {
                monthly = monthly.add(CostCalculator.fullMonth(line, prices, set, servers));
            }
        }
        return monthly;
    }

    /** Schools needed so that the average price covers the yearly cost; null when there is no price to divide by. */
    public static Integer breakEven(BigDecimal yearlyCost, BigDecimal averagePrice) {
        if (averagePrice == null || averagePrice.signum() <= 0) return null;
        if (yearlyCost.signum() <= 0) return 0;
        return yearlyCost.divide(averagePrice, 0, RoundingMode.CEILING).intValueExact();
    }

    /** Yearly income, cost and profit for N schools. Server and database costs grow with the number of servers. */
    public static Projection project(int schools, BigDecimal averagePrice, List<CostLine> lines, YearMonth month,
                                     OraclePrices prices, Settings set) {
        int perServer = Math.max(1, set.schoolsPerServer());
        int servers = Math.max(1, (schools + perServer - 1) / perServer);
        BigDecimal monthly = monthlyCost(lines, month, prices, set, servers);
        BigDecimal support = set.supportCostPerSchoolMonth().multiply(BigDecimal.valueOf(schools));
        BigDecimal cost = monthly.add(support).multiply(BigDecimal.valueOf(12)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal income = averagePrice.multiply(BigDecimal.valueOf(schools)).setScale(2, RoundingMode.HALF_UP);
        return new Projection(schools, income, cost, income.subtract(cost));
    }
}
