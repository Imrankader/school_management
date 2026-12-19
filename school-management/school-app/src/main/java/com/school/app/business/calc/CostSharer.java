package com.school.app.business.calc;

import com.school.app.business.model.CostCategory;
import com.school.app.business.model.SchoolFacts;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToLongFunction;

/** R6: each school's share of the month's costs. A share, not a bill. */
public final class CostSharer {

    private CostSharer() { }

    /**
     * school id to its share of all lines. Server and website costs follow requests, database costs follow data
     * size, the rest is equal. When nobody counts on the first basis it falls back to students, then to equal.
     * Per line the shares add up to the line's amount to the paisa.
     */
    public static Map<Long, BigDecimal> share(List<CostLine> lines, List<SchoolFacts> schools) {
        Map<Long, BigDecimal> out = new LinkedHashMap<>();
        for (SchoolFacts s : schools) out.put(s.id(), BigDecimal.ZERO.setScale(2));
        if (schools.isEmpty()) return out;
        for (CostLine line : lines) {
            BigDecimal[] parts = allocate(line.amount().setScale(2, RoundingMode.HALF_UP), weights(line.cost().category(), schools));
            for (int i = 0; i < schools.size(); i++) {
                out.merge(schools.get(i).id(), parts[i], BigDecimal::add);
            }
        }
        return out;
    }

    /**
     * A yearly cost split by the number of students only. Prices use this and not the month's use, which jumps about:
     * on the first day of a month one busy school would be asked to pay for everyone.
     */
    public static Map<Long, BigDecimal> byStudents(BigDecimal total, List<SchoolFacts> schools) {
        Map<Long, BigDecimal> out = new LinkedHashMap<>();
        long[] w = schools.stream().mapToLong(SchoolFacts::students).toArray();
        boolean nobody = java.util.Arrays.stream(w).sum() <= 0;
        BigDecimal[] parts = nobody ? null : allocate(total.setScale(2, RoundingMode.HALF_UP), w);
        for (int i = 0; i < schools.size(); i++) {
            out.put(schools.get(i).id(), nobody ? BigDecimal.ZERO.setScale(2) : parts[i]);
        }
        return out;
    }

    private static long[] weights(CostCategory category, List<SchoolFacts> schools) {
        ToLongFunction<SchoolFacts> basis = switch (category) {
            case SERVER, WEBSITE -> SchoolFacts::requests;
            case DATABASE -> SchoolFacts::dataBytes;
            default -> s -> 1L;
        };
        long[] w = schools.stream().mapToLong(basis).toArray();
        if (java.util.Arrays.stream(w).sum() <= 0) w = schools.stream().mapToLong(SchoolFacts::students).toArray();
        if (java.util.Arrays.stream(w).sum() <= 0) w = schools.stream().mapToLong(s -> 1L).toArray();
        return w;
    }

    /** Splits total by weight, rounded to paise; the rounding difference goes to the largest share. */
    private static BigDecimal[] allocate(BigDecimal total, long[] weights) {
        BigDecimal sum = BigDecimal.valueOf(java.util.Arrays.stream(weights).sum());
        BigDecimal[] parts = new BigDecimal[weights.length];
        BigDecimal given = BigDecimal.ZERO;
        int largest = 0;
        for (int i = 0; i < weights.length; i++) {
            parts[i] = total.multiply(BigDecimal.valueOf(weights[i])).divide(sum, 2, RoundingMode.HALF_UP);
            given = given.add(parts[i]);
            if (parts[i].compareTo(parts[largest]) > 0) largest = i;
        }
        parts[largest] = parts[largest].add(total.subtract(given));
        return parts;
    }
}
