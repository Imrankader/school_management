package com.school.app.business.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Money received. Never deleted, only voided. */
public record Payment (Long id, long schoolId, String schoolName, BigDecimal amount, PaymentType type, LocalDate paidOn,
                      String method, String note, String createdBy, LocalDateTime createdAt,
                      LocalDateTime voidedAt, String voidReason) { }
