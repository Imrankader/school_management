package com.school.app.business.model;

import java.math.BigDecimal;

/** Size of an Oracle server for the price calculation. */
public record OracleSize (BigDecimal ocpus, BigDecimal memoryGb, BigDecimal diskGb, int vpu, boolean freeAllowance) { }
