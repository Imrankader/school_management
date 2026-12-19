package com.school.app.business.calc;

import java.math.BigDecimal;

/** A forecast for a number of schools, per year. */
public record Projection(int schools, BigDecimal income, BigDecimal cost, BigDecimal profit) { }
