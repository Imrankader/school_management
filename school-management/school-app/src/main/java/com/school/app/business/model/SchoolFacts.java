package com.school.app.business.model;

import java.time.LocalDate;

/** What is known about one school in one month. */
public record SchoolFacts (long id, String name, boolean active, String planType, LocalDate subscriptionEnd, int students,
                          long requests, long logins, int activeUsers, long dataBytes) { }
