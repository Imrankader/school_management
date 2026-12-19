package com.school.app.business.calc;

import com.school.app.business.model.OraclePrices;
import com.school.app.business.model.Settings;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/** Everything the advice rules look at. */
public record AdviceInput(YearMonth month, LocalDate today, List<CostLine> lines, BigDecimal profit, BigDecimal averagePrice,
                          List<SchoolResult> schools, int deletedSchools, long deletedBytes, OraclePrices prices,
                          Settings settings) { }
