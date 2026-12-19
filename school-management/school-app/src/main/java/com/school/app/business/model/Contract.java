package com.school.app.business.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/** What one school agreed to pay. endDate null = open. */
public record Contract (long schoolId, String schoolName, BigDecimal agreedAnnualPrice, BigDecimal setupFee,
                       LocalDate startDate, LocalDate endDate, String note) { }
