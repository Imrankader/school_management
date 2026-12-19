package com.school.app.business.calc;

import com.school.app.business.model.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Shared sample data for the money-rule tests: the starting values of the real application. */
final class Fixtures {

    private Fixtures() { }

    static BigDecimal bd(String v) { return new BigDecimal(v); }

    static OraclePrices prices() {
        return new OraclePrices(bd("0.9298"), bd("0.13947"), bd("2.37099"), bd("0.158066"), LocalDateTime.of(2026, 12, 19, 0, 0));
    }

    static Settings settings() { return settings(0); }

    static Settings settings(int supportPerSchool) {
        return new Settings(bd("93"), bd("40"), bd("1500"), bd("9000"), bd("200"), 50, bd(String.valueOf(supportPerSchool)));
    }

    static List<Plan> plans() {
        return List.of(
                new Plan(1L, "Small", 0, 300, bd("18000"), bd("0"), bd("3000")),
                new Plan(2L, "Medium", 301, 700, bd("32000"), bd("0"), bd("5000")),
                new Plan(3L, "Large", 701, 1200, bd("58000"), bd("0"), bd("10000")),
                new Plan(4L, "Very Large", 1201, null, bd("58000"), bd("40"), bd("10000")));
    }

    static Cost manual(long id, String name, CostCategory cat, BillingCycle cycle, String amount, Currency cur,
                       LocalDate start, LocalDate end, boolean credits) {
        return new Cost(id, name, cat, "x", CalcMode.MANUAL, bd(amount), cur, cycle, start, end, credits, null, null);
    }

    static Cost monthly(long id, String name, CostCategory cat, String amount) {
        return manual(id, name, cat, BillingCycle.MONTHLY, amount, Currency.INR, LocalDate.of(2026, 1, 1), null, false);
    }

    static Cost oracle(long id, OracleSize size, LocalDate start, LocalDate end) {
        return new Cost(id, "Oracle", CostCategory.SERVER, "Oracle", CalcMode.ORACLE, bd("0"), Currency.INR,
                BillingCycle.MONTHLY, start, end, false, size, null);
    }

    static SchoolFacts school(long id, long requests, long bytes, int students) {
        return new SchoolFacts(id, "School " + id, true, "TRIAL", null, students, requests, 0, 0, bytes);
    }
}
