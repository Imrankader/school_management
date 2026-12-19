package com.school.app.business.calc;

import com.school.app.business.model.Contract;
import com.school.app.business.model.SchoolFacts;

import java.math.BigDecimal;

/**
 * Everything calculated about one school in one month. status: NO_PRICE, LOSS or PROFIT.
 * monthlyShare follows this month's use. yearlyCost is what a normal year costs for its number of students, and
 * suggestedPrice is built on it (null when nothing is known to build on).
 */
public record SchoolResult(SchoolFacts facts, Contract contract, BigDecimal monthlyShare, BigDecimal monthlyProfit,
                           BigDecimal yearlyCost, BigDecimal balance, BigDecimal suggestedPrice, String status) { }
