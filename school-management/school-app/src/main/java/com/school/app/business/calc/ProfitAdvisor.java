package com.school.app.business.calc;

import com.school.app.business.model.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Spec section 7: what the owner should look at, in order. The advice never claims a price is agreed or a saving certain. */
public final class ProfitAdvisor {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final BigDecimal BIG_COST_PERCENT = BigDecimal.valueOf(60);

    private ProfitAdvisor() { }

    public static List<Advice> advise(AdviceInput in) {
        List<Advice> out = new ArrayList<>();
        List<CostLine> lines = in.lines();
        BigDecimal total = lines.stream().map(CostLine::amount).reduce(BigDecimal.ZERO, BigDecimal::add);

        if (lines.isEmpty()) {
            out.add(new Advice("NO_COSTS", "warning",
                    "Enter your hosting costs first. Without them the profit shown here is not real.", "costs"));
        }
        if (in.profit().signum() < 0) {
            out.add(new Advice("LOSS", "danger", lossText(in), "schools"));
        }

        List<SchoolResult> active = in.schools().stream().filter(s -> s.facts().active()).toList();
        List<SchoolResult> noPrice = active.stream().filter(s -> "NO_PRICE".equals(s.status())).toList();
        if (!noPrice.isEmpty()) {
            BigDecimal bring = noPrice.stream().map(SchoolResult::suggestedPrice).filter(java.util.Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            int n = noPrice.size();
            out.add(new Advice("NO_PRICE", "warning", n + (n == 1 ? " school uses" : " schools use")
                    + " the app without an agreed price."
                    + (bring.signum() > 0 ? " At the suggested price " + (n == 1 ? "it" : "they") + " would bring "
                    + Rupees.format(bring) + " a year." : ""), "schools"));
        }
        for (SchoolResult s : active) {
            // judged on a whole year: one expensive month is no reason to ask a school for more
            if (s.contract() != null && !"NO_PRICE".equals(s.status()) && s.suggestedPrice() != null
                    && s.contract().agreedAnnualPrice().compareTo(s.yearlyCost()) < 0) {
                out.add(new Advice("SCHOOL_LOSS", "warning", s.facts().name() + " pays "
                        + Rupees.format(s.contract().agreedAnnualPrice()) + " a year but costs about "
                        + Rupees.format(s.yearlyCost()) + ". Ask for at least "
                        + Rupees.format(s.suggestedPrice()) + " at renewal.", "schools"));
            }
        }
        for (SchoolResult s : in.schools()) {
            if (s.balance() != null && s.balance().signum() > 0) {
                out.add(new Advice("OVERDUE", "warning",
                        s.facts().name() + " still has to pay " + Rupees.format(s.balance()) + ".", "payments"));
            }
        }
        for (SchoolResult s : active) {
            LocalDate end = s.facts().subscriptionEnd();
            if (end == null) continue;
            if (end.isBefore(in.today())) {
                out.add(new Advice("RENEWAL", "warning",
                        s.facts().name() + ": the subscription ended on " + DATE.format(end) + ".", "schools"));
            } else if (ChronoUnit.DAYS.between(in.today(), end) <= 30) {
                out.add(new Advice("RENEWAL", "warning", s.facts().name() + ": the subscription ends on "
                        + DATE.format(end) + ". Agree the renewal now.", "schools"));
            }
        }

        oracleSaves(in).ifPresent(out::add);

        BigDecimal credits = lines.stream().filter(l -> l.cost().coveredByCredits()).map(CostLine::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (credits.signum() > 0) {
            out.add(new Advice("CREDITS", "info", Rupees.format(credits)
                    + " a month is paid by free credits now. You will have to pay it when they run out.", "costs"));
        }
        if (lines.size() >= 2 && total.signum() > 0) {
            CostLine biggest = lines.stream().max(java.util.Comparator.comparing(CostLine::amount)).orElseThrow();
            BigDecimal percent = biggest.amount().multiply(BigDecimal.valueOf(100)).divide(total, 2, RoundingMode.HALF_UP);
            if (percent.compareTo(BIG_COST_PERCENT) > 0) {
                out.add(new Advice("BIG_COST", "info", biggest.cost().name() + " is "
                        + percent.setScale(0, RoundingMode.HALF_UP) + "% of your costs. Look there first when you want to save.", "costs"));
            }
        }
        if (in.deletedSchools() > 0) {
            int n = in.deletedSchools();
            out.add(new Advice("OLD_DATA", "info", n + (n == 1 ? " deleted school still has" : " deleted schools still have")
                    + " data in the database (" + size(in.deletedBytes()) + ").", "schools"));
        }
        return out;
    }

    /** A one-time cost does not come back, so only the rest of the loss is turned into "n more schools". */
    private static String lossText(AdviceInput in) {
        BigDecimal loss = in.profit().negate();
        BigDecimal once = in.lines().stream().filter(l -> l.cost().billingCycle() == BillingCycle.ONE_TIME)
                .map(CostLine::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal regular = loss.subtract(once);
        if (once.signum() > 0 && regular.signum() <= 0) {
            return "You are losing " + Rupees.format(loss) + " this month because of " + Rupees.format(once)
                    + " of one-time costs. Your regular costs are covered.";
        }
        String text = once.signum() > 0
                ? "You are losing " + Rupees.format(loss) + " this month, " + Rupees.format(once) + " of it one-time costs."
                : "You are losing " + Rupees.format(loss) + " a month.";
        if (in.averagePrice() != null && in.averagePrice().signum() > 0) {
            long n = regular.multiply(BigDecimal.valueOf(12)).divide(in.averagePrice(), 0, RoundingMode.CEILING).longValueExact();
            text += " " + n + " more " + (n == 1 ? "school" : "schools") + " at " + Rupees.format(in.averagePrice())
                    + " a year would cover " + (once.signum() > 0 ? "the rest." : "it.");
        }
        return text;
    }

    /** Recurring server and database costs that are not on Oracle, against a full-price Oracle server of 2 / 12 / 50. */
    private static java.util.Optional<Advice> oracleSaves(AdviceInput in) {
        boolean usesOracle = in.lines().stream().anyMatch(l -> l.cost().calcMode() == CalcMode.ORACLE);
        if (usesOracle) return java.util.Optional.empty();
        BigDecimal current = BigDecimal.ZERO;
        for (CostLine l : in.lines()) {
            Cost c = l.cost();
            boolean serverOrDatabase = c.category() == CostCategory.SERVER || c.category() == CostCategory.DATABASE;
            if (serverOrDatabase && c.billingCycle() != BillingCycle.ONE_TIME) {
                current = current.add(CostCalculator.fullMonth(l, in.prices(), in.settings(), 1));
            }
        }
        OracleSize reference = new OracleSize(BigDecimal.valueOf(2), BigDecimal.valueOf(12), BigDecimal.valueOf(50), 10, false);
        BigDecimal oracle = OracleCostCalculator.cost(reference, CostCalculator.FORECAST_DAYS, CostCalculator.FORECAST_DAYS,
                in.prices(), in.settings());
        BigDecimal saving = current.subtract(oracle);
        if (saving.signum() <= 0) return java.util.Optional.empty();
        return java.util.Optional.of(new Advice("ORACLE_SAVES", "info", "Moving to Oracle would save about "
                + Rupees.format(saving.setScale(0, RoundingMode.HALF_UP)) + " a month, even at full price.", "costs"));
    }

    private static String size(long bytes) {
        if (bytes >= 1L << 30) return String.format(Locale.ENGLISH, "%.1f GB", bytes / (double) (1L << 30));
        if (bytes >= 1L << 20) return String.format(Locale.ENGLISH, "%.1f MB", bytes / (double) (1L << 20));
        if (bytes >= 1L << 10) return String.format(Locale.ENGLISH, "%.1f KB", bytes / (double) (1L << 10));
        return bytes + " B";
    }
}
