package com.school.app.business.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Something the business pays for. oracle is null unless calcMode is ORACLE. */
public record Cost (Long id, String name, CostCategory category, String provider, CalcMode calcMode, BigDecimal amount,
                   Currency currency, BillingCycle billingCycle, LocalDate startDate, LocalDate endDate,
                   boolean coveredByCredits, OracleSize oracle, String note) { }
