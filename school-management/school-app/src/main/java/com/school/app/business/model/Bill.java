package com.school.app.business.model;

import java.math.BigDecimal;
import java.time.YearMonth;

/** A real bill for one cost in one month; it replaces the estimate. */
public record Bill (long costId, YearMonth month, BigDecimal amount, Currency currency, String note) { }
