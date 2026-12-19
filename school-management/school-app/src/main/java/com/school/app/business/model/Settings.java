package com.school.app.business.model;

import java.math.BigDecimal;

/** The owner-editable numbers the calculations use. */
public record Settings (BigDecimal usdInrRate, BigDecimal targetMarginPercent, BigDecimal oracleFreeOcpuHours,
                       BigDecimal oracleFreeGbHours, BigDecimal oracleFreeDiskGb, int schoolsPerServer,
                       BigDecimal supportCostPerSchoolMonth) { }
