package com.school.app.business.calc;

import com.school.app.business.model.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/** R4: what each cost comes to in a month. */
public final class CostCalculator {

    /** The month length used when a forecast needs "a normal month". */
    static final int FORECAST_DAYS = 30;

    private CostCalculator() { }

    /**
     * One line per cost that is active in the month (or has a real bill for it). A real bill replaces the
     * estimate. A cost that is active but comes to zero (an Oracle server inside the free allowance) still gets a
     * line, because it is a cost the owner has entered.
     */
    public static List<CostLine> lines(List<Cost> costs, List<Bill> bills, YearMonth month, OraclePrices prices, Settings set) {
        List<CostLine> out = new ArrayList<>();
        int daysInMonth = month.lengthOfMonth();
        for (Cost c : costs) {
            Bill bill = bills.stream().filter(b -> b.costId() == c.id() && b.month().equals(month)).findFirst().orElse(null);
            if (bill != null) {
                out.add(new CostLine(c, toRupees(bill.amount(), bill.currency(), set).setScale(2, RoundingMode.HALF_UP), true));
                continue;
            }
            BigDecimal amount = estimate(c, month, daysInMonth, prices, set);
            if (amount != null) out.add(new CostLine(c, amount.setScale(2, RoundingMode.HALF_UP), false));
        }
        return out;
    }

    /** The estimate for the month, or null when the cost is not active in it. */
    private static BigDecimal estimate(Cost c, YearMonth month, int daysInMonth, OraclePrices prices, Settings set) {
        if (c.calcMode() == CalcMode.ORACLE) {
            int days = Days.active(c.startDate(), c.endDate(), month);
            if (days == 0) return null;
            return c.oracle() == null ? BigDecimal.ZERO
                    : OracleCostCalculator.cost(c.oracle(), days, daysInMonth, prices, set);
        }
        if (c.billingCycle() == BillingCycle.ONE_TIME) {
            return YearMonth.from(c.startDate()).equals(month) ? toRupees(c.amount(), c.currency(), set) : null;
        }
        int days = Days.active(c.startDate(), c.endDate(), month);
        if (days == 0) return null;
        BigDecimal perMonth = c.billingCycle() == BillingCycle.YEARLY
                ? c.amount().divide(BigDecimal.valueOf(12), 10, RoundingMode.HALF_UP) : c.amount();
        BigDecimal share = BigDecimal.valueOf(days).divide(BigDecimal.valueOf(daysInMonth), 10, RoundingMode.HALF_UP);
        return toRupees(perMonth.multiply(share), c.currency(), set);
    }

    /**
     * What this cost comes to in a whole normal month, for forecasts and savings advice. A real bill keeps its
     * amount. ONE_TIME costs are not monthly and give zero. servers: how many servers' worth the business would
     * need; it multiplies SERVER and DATABASE costs only (an Oracle one is recalculated at the bigger size).
     */
    static BigDecimal fullMonth(CostLine line, OraclePrices prices, Settings set, int servers) {
        Cost c = line.cost();
        boolean scales = c.category() == CostCategory.SERVER || c.category() == CostCategory.DATABASE;
        int k = scales ? Math.max(1, servers) : 1;
        if (line.realBill()) return line.amount().multiply(BigDecimal.valueOf(k));
        if (c.calcMode() == CalcMode.ORACLE) {
            OracleSize o = c.oracle();
            if (o == null) return BigDecimal.ZERO;
            BigDecimal factor = BigDecimal.valueOf(k);
            OracleSize bigger = new OracleSize(o.ocpus().multiply(factor), o.memoryGb().multiply(factor),
                    o.diskGb().multiply(factor), o.vpu(), o.freeAllowance());
            return OracleCostCalculator.cost(bigger, FORECAST_DAYS, FORECAST_DAYS, prices, set);
        }
        BigDecimal perMonth = switch (c.billingCycle()) {
            case MONTHLY -> c.amount();
            case YEARLY -> c.amount().divide(BigDecimal.valueOf(12), 10, RoundingMode.HALF_UP);
            case ONE_TIME -> BigDecimal.ZERO;
        };
        return toRupees(perMonth, c.currency(), set).multiply(BigDecimal.valueOf(k));
    }

    private static BigDecimal toRupees(BigDecimal amount, Currency currency, Settings set) {
        return currency == Currency.USD ? amount.multiply(set.usdInrRate()) : amount;
    }
}
