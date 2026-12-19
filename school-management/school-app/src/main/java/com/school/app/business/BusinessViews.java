package com.school.app.business;

import com.school.app.business.calc.Advice;
import com.school.app.business.calc.Projection;
import com.school.app.business.model.CalcMode;
import com.school.app.business.model.BillingCycle;
import com.school.app.business.model.Contract;
import com.school.app.business.model.CostCategory;
import com.school.app.business.model.Currency;
import com.school.app.business.model.OraclePrices;
import com.school.app.business.model.OracleSize;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** What the owner API answers. Months are text like 2026-12. Nothing here holds personal data of students, parents or staff. */
public final class BusinessViews {

    private BusinessViews() { }

    public record Me(String name, String email) { }

    public record CategoryAmount(CostCategory category, BigDecimal amount) { }

    public record TrendPoint(String month, BigDecimal earned, BigDecimal cost, BigDecimal profit) { }

    public record Year(String label, BigDecimal earned, BigDecimal received, BigDecimal cost, BigDecimal profit) { }

    public record Overview(String month, BigDecimal earned, BigDecimal received, BigDecimal cost, BigDecimal creditsCovered,
                           BigDecimal profit, BigDecimal marginPercent, Integer breakEvenSchools, BigDecimal averagePrice,
                           int activeSchools, int payingSchools, boolean hasCosts, List<CategoryAmount> costByCategory,
                           List<TrendPoint> trend, Year year, List<Advice> advice) { }

    public record SchoolRow(long id, String name, boolean active, String planType, LocalDate subscriptionEnd, int students,
                            int activeUsers, long requests, long logins, long dataBytes, Contract contract,
                            BigDecimal yearlyCost, BigDecimal suggestedPrice, BigDecimal costShare,
                            BigDecimal earned, BigDecimal profit, BigDecimal balance, String status) { }

    public record DeletedContract(Contract contract, BigDecimal earned, BigDecimal balance) { }

    public record DeletedSchools(int count, long bytes) { }

    public record Schools(String month, String countingSince, long totalDatabaseBytes, boolean storageComplete,
                          DeletedSchools deletedSchools, BigDecimal targetMarginPercent, List<SchoolRow> schools, List<DeletedContract> deletedContracts) { }

    /** A cost with what it comes to in the month asked for. */
    public record CostRow(Long id, String name, CostCategory category, String provider, CalcMode calcMode, BigDecimal amount,
                          Currency currency, BillingCycle billingCycle, LocalDate startDate, LocalDate endDate,
                          boolean coveredByCredits, OracleSize oracle, String note, BigDecimal monthAmount, boolean realBill) { }

    public record BillRow(long costId, String month, BigDecimal amount, Currency currency, String note) { }

    public record Costs(String month, List<CostRow> costs, List<BillRow> bills, BigDecimal total, OraclePrices oraclePrices) { }

    public record PriceRefresh(boolean updated, String message, OraclePrices prices) { }

    /** agreed: the average is over agreed prices, not over suggested ones. averagePrice is null when neither exists. */
    public record ProjectionAnswer(BigDecimal averagePrice, boolean agreed, int schoolsPerServer, List<Projection> rows) { }

    public record Measured(boolean complete, List<String> failed) { }
}
