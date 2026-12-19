package com.school.app.business.calc;

/** One piece of advice. severity: danger, warning or info. page: the owner page that helps (costs, schools, payments). */
public record Advice(String code, String severity, String text, String page) { }
