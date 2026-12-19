package com.school.app.business.calc;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;

/** Counting days of a month that fall inside a period. */
final class Days {

    private Days() { }

    /** Days of the month from start to end, both included. A null end means the period is open. */
    static int active(LocalDate start, LocalDate end, YearMonth month) {
        LocalDate from = start.isAfter(month.atDay(1)) ? start : month.atDay(1);
        LocalDate to = (end == null || end.isAfter(month.atEndOfMonth())) ? month.atEndOfMonth() : end;
        return to.isBefore(from) ? 0 : (int) ChronoUnit.DAYS.between(from, to) + 1;
    }
}
