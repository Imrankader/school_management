package com.school.app.business.model;

import java.math.BigDecimal;

/** A price-list row. maxStudents null = no upper limit. */
public record Plan (Long id, String name, int minStudents, Integer maxStudents, BigDecimal annualPrice,
                   BigDecimal extraPerStudent, BigDecimal setupFee) { }
