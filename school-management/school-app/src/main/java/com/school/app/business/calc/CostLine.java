package com.school.app.business.calc;

import com.school.app.business.model.Cost;

import java.math.BigDecimal;

/** What one cost comes to in one month, in rupees. realBill: the amount is from an entered bill, not an estimate. */
public record CostLine(Cost cost, BigDecimal amount, boolean realBill) { }
