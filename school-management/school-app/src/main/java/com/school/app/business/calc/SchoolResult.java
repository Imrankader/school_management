package com.school.app.business.calc;

import com.school.app.business.model.Contract;
import com.school.app.business.model.SchoolFacts;

import java.math.BigDecimal;

/** Everything calculated about one school in one month. status: NO_PRICE, LOSS or PROFIT. */
public record SchoolResult(SchoolFacts facts, Contract contract, BigDecimal monthlyShare, BigDecimal monthlyProfit,
                           BigDecimal balance, Suggestion suggestion, String status, BigDecimal planPrice) { }
