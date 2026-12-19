package com.school.app.business.calc;

import java.math.BigDecimal;

/** A suggested yearly price, and whether the school's cost share (not the price list) decided it. */
public record Suggestion(BigDecimal price, boolean fromCosts) { }
