package com.school.app.business.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Oracle list prices in INR. */
public record OraclePrices (BigDecimal ocpuHour, BigDecimal gbHour, BigDecimal diskGbMonth, BigDecimal perfUnitMonth,
                           LocalDateTime fetchedAt) { }
