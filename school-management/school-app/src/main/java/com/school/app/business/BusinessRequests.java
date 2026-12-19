package com.school.app.business;

import com.school.app.business.model.BillingCycle;
import com.school.app.business.model.CalcMode;
import com.school.app.business.model.CostCategory;
import com.school.app.business.model.Currency;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** What the owner pages send. Plain holders: every rule is checked in BusinessService, with a sentence for the page. */
public final class BusinessRequests {

    private BusinessRequests() { }

    public record ContractRequest(BigDecimal agreedAnnualPrice, BigDecimal setupFee, LocalDate startDate, LocalDate endDate,
                                  String note) { }

    /** type is text so a wrong value gets a readable sentence instead of a parse error. */
    public record PaymentRequest(Long schoolId, BigDecimal amount, String type, LocalDate paidOn, String method, String note) { }

    public record VoidRequest(String reason) { }

    public record PlanRequest(String name, Integer minStudents, Integer maxStudents, BigDecimal annualPrice,
                              BigDecimal extraPerStudent, BigDecimal setupFee) { }

    public record OracleSizeRequest(BigDecimal ocpus, BigDecimal memoryGb, BigDecimal diskGb, Integer vpu, Boolean freeAllowance) { }

    public record CostRequest(String name, CostCategory category, String provider, CalcMode calcMode, BigDecimal amount,
                              Currency currency, BillingCycle billingCycle, LocalDate startDate, LocalDate endDate,
                              Boolean coveredByCredits, OracleSizeRequest oracle, String note) { }

    public record BillRequest(BigDecimal amount, Currency currency, String note) { }

    public record MoveToOracleRequest(LocalDate date, BigDecimal ocpus, BigDecimal memoryGb, BigDecimal diskGb, Integer vpu,
                                      Boolean freeAllowance, List<Long> endCostIds) { }
}
