package com.school.app.business.store;

import com.school.app.business.model.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Plain JDBC access to the owner's data in the auth database. No rules here: see the calc package. */
@Repository
public class BusinessStore {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public BusinessStore(@Qualifier("authDataSource") DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
        this.tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    // ---------------------------------------------------------------- plans

    public List<Plan> plans() {
        return jdbc.query("SELECT * FROM business_plans ORDER BY min_students", PLAN);
    }

    public void replacePlans(List<Plan> plans) {
        tx.executeWithoutResult(status -> {
            jdbc.update("DELETE FROM business_plans");
            for (Plan p : plans) {
                jdbc.update("INSERT INTO business_plans (name, min_students, max_students, annual_price, extra_per_student, setup_fee) "
                                + "VALUES (?,?,?,?,?,?)",
                        p.name(), p.minStudents(), p.maxStudents(), p.annualPrice(), p.extraPerStudent(), p.setupFee());
            }
        });
    }

    // ------------------------------------------------------------ contracts

    public List<Contract> contracts() {
        return jdbc.query("SELECT * FROM business_contracts ORDER BY school_name, school_id", CONTRACT);
    }

    public void saveContract(Contract c, String by) {
        jdbc.update("INSERT INTO business_contracts (school_id, school_name, agreed_annual_price, setup_fee, start_date, end_date, note, updated_by, updated_at) "
                        + "VALUES (?,?,?,?,?,?,?,?,(now() AT TIME ZONE 'Asia/Kolkata')) "
                        + "ON CONFLICT (school_id) DO UPDATE SET school_name = EXCLUDED.school_name, "
                        + "agreed_annual_price = EXCLUDED.agreed_annual_price, setup_fee = EXCLUDED.setup_fee, "
                        + "start_date = EXCLUDED.start_date, end_date = EXCLUDED.end_date, note = EXCLUDED.note, "
                        + "updated_by = EXCLUDED.updated_by, updated_at = EXCLUDED.updated_at",
                c.schoolId(), c.schoolName(), c.agreedAnnualPrice(), c.setupFee(), date(c.startDate()), date(c.endDate()),
                c.note(), by);
    }

    // ------------------------------------------------------------- payments

    public List<Payment> payments() {
        return jdbc.query("SELECT * FROM business_payments ORDER BY paid_on DESC, id DESC", PAYMENT);
    }

    public Payment addPayment(Payment p) {
        Long id = jdbc.queryForObject(
                "INSERT INTO business_payments (school_id, school_name, amount, type, paid_on, method, note, created_by, created_at) "
                        + "VALUES (?,?,?,?,?,?,?,?,COALESCE(?, (now() AT TIME ZONE 'Asia/Kolkata'))) RETURNING id",
                Long.class, p.schoolId(), p.schoolName(), p.amount(), p.type().name(), date(p.paidOn()), p.method(),
                p.note(), p.createdBy(), p.createdAt() == null ? null : Timestamp.valueOf(p.createdAt()));
        return jdbc.queryForObject("SELECT * FROM business_payments WHERE id = ?", PAYMENT, id);
    }

    /** True when a payment was voided now; false when it does not exist or was already voided. */
    public boolean voidPayment(long id, String reason) {
        return jdbc.update("UPDATE business_payments SET voided_at = (now() AT TIME ZONE 'Asia/Kolkata'), void_reason = ? "
                + "WHERE id = ? AND voided_at IS NULL", reason, id) == 1;
    }

    // ---------------------------------------------------------------- costs

    public List<Cost> costs() {
        return jdbc.query("SELECT * FROM business_costs ORDER BY id", COST);
    }

    /** Inserts when the id is null, otherwise updates that row. */
    public Cost saveCost(Cost c) {
        OracleSize o = c.oracle();
        Object[] values = {c.name(), c.category().name(), c.provider(), c.calcMode().name(), c.amount(),
                c.currency().name(), c.billingCycle().name(), date(c.startDate()), date(c.endDate()), c.coveredByCredits(),
                o == null ? null : o.ocpus(), o == null ? null : o.memoryGb(), o == null ? null : o.diskGb(),
                o == null ? null : o.vpu(), o == null ? null : o.freeAllowance(), c.note()};
        Long id = c.id();
        if (id == null) {
            id = jdbc.queryForObject("INSERT INTO business_costs (name, category, provider, calc_mode, amount, currency, billing_cycle, "
                    + "start_date, end_date, covered_by_credits, oracle_ocpus, oracle_memory_gb, oracle_disk_gb, oracle_vpu, "
                    + "oracle_free_allowance, note) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) RETURNING id", Long.class, values);
        } else {
            Object[] withId = java.util.Arrays.copyOf(values, values.length + 1);
            withId[values.length] = id;
            jdbc.update("UPDATE business_costs SET name=?, category=?, provider=?, calc_mode=?, amount=?, currency=?, billing_cycle=?, "
                    + "start_date=?, end_date=?, covered_by_credits=?, oracle_ocpus=?, oracle_memory_gb=?, oracle_disk_gb=?, "
                    + "oracle_vpu=?, oracle_free_allowance=?, note=? WHERE id=?", withId);
        }
        return jdbc.queryForObject("SELECT * FROM business_costs WHERE id = ?", COST, id);
    }

    /** One transaction: the given costs get their new end dates and the Oracle cost is added. Nothing changes if any part fails. */
    public Cost moveToOracle(Cost oracleCost, Map<Long, LocalDate> newEnds) {
        return tx.execute(status -> {
            newEnds.forEach((id, end) -> jdbc.update("UPDATE business_costs SET end_date = ? WHERE id = ?", date(end), id));
            return saveCost(oracleCost);
        });
    }

    public List<Bill> bills() {
        return jdbc.query("SELECT * FROM business_cost_bills ORDER BY cost_id, bill_month", (rs, n) ->
                new Bill(rs.getLong("cost_id"), YearMonth.from(rs.getDate("bill_month").toLocalDate()),
                        rs.getBigDecimal("amount"), Currency.valueOf(rs.getString("currency")), rs.getString("note")));
    }

    public void saveBill(Bill b) {
        jdbc.update("INSERT INTO business_cost_bills (cost_id, bill_month, amount, currency, note) VALUES (?,?,?,?,?) "
                        + "ON CONFLICT (cost_id, bill_month) DO UPDATE SET amount = EXCLUDED.amount, "
                        + "currency = EXCLUDED.currency, note = EXCLUDED.note",
                b.costId(), date(b.month().atDay(1)), b.amount(), b.currency().name(), b.note());
    }

    public boolean deleteBill(long costId, YearMonth month) {
        return jdbc.update("DELETE FROM business_cost_bills WHERE cost_id = ? AND bill_month = ?", costId, date(month.atDay(1))) == 1;
    }

    // --------------------------------------------------------- oracle prices

    public OraclePrices oraclePrices() {
        Map<String, BigDecimal> price = new java.util.HashMap<>();
        LocalDateTime[] fetched = {null};
        jdbc.query("SELECT part_number, unit_price, fetched_at FROM business_oracle_prices", rs -> {
            price.put(rs.getString("part_number"), rs.getBigDecimal("unit_price"));
            LocalDateTime at = rs.getTimestamp("fetched_at").toLocalDateTime();
            if (fetched[0] == null || at.isAfter(fetched[0])) fetched[0] = at;
        });
        return new OraclePrices(price.get("B93297"), price.get("B93298"), price.get("B91961"), price.get("B91962"), fetched[0]);
    }

    public void saveOraclePrices(OraclePrices p) {
        Timestamp at = Timestamp.valueOf(p.fetchedAt());
        tx.executeWithoutResult(status -> {
            upsertPrice("B93297", "OCPU per hour", p.ocpuHour(), at);
            upsertPrice("B93298", "Memory GB per hour", p.gbHour(), at);
            upsertPrice("B91961", "Block storage GB per month", p.diskGbMonth(), at);
            upsertPrice("B91962", "Storage performance unit per month", p.perfUnitMonth(), at);
        });
    }

    private void upsertPrice(String part, String label, BigDecimal value, Timestamp at) {
        jdbc.update("INSERT INTO business_oracle_prices (part_number, label, unit_price, fetched_at) VALUES (?,?,?,?) "
                        + "ON CONFLICT (part_number) DO UPDATE SET unit_price = EXCLUDED.unit_price, fetched_at = EXCLUDED.fetched_at",
                part, label, value, at);
    }

    // ------------------------------------------------------------- settings

    public Settings settings() {
        Map<String, String> m = jdbc.query("SELECT setting_key, setting_value FROM business_settings", rs -> {
            Map<String, String> out = new java.util.HashMap<>();
            while (rs.next()) out.put(rs.getString(1), rs.getString(2));
            return out;
        });
        return new Settings(dec(m, "usd_inr_rate", "93"), dec(m, "target_margin_percent", "40"),
                dec(m, "oracle_free_ocpu_hours", "1500"), dec(m, "oracle_free_gb_hours", "9000"),
                dec(m, "oracle_free_disk_gb", "200"), dec(m, "schools_per_server", "50").intValue(),
                dec(m, "support_cost_per_school_month", "0"));
    }

    public void saveSettings(Settings s) {
        Map<String, String> values = new java.util.LinkedHashMap<>();
        values.put("usd_inr_rate", s.usdInrRate().toPlainString());
        values.put("target_margin_percent", s.targetMarginPercent().toPlainString());
        values.put("oracle_free_ocpu_hours", s.oracleFreeOcpuHours().toPlainString());
        values.put("oracle_free_gb_hours", s.oracleFreeGbHours().toPlainString());
        values.put("oracle_free_disk_gb", s.oracleFreeDiskGb().toPlainString());
        values.put("schools_per_server", String.valueOf(s.schoolsPerServer()));
        values.put("support_cost_per_school_month", s.supportCostPerSchoolMonth().toPlainString());
        tx.executeWithoutResult(status -> values.forEach((k, v) -> jdbc.update(
                "INSERT INTO business_settings (setting_key, setting_value) VALUES (?,?) "
                        + "ON CONFLICT (setting_key) DO UPDATE SET setting_value = EXCLUDED.setting_value", k, v)));
    }

    private static BigDecimal dec(Map<String, String> m, String key, String fallback) {
        try {
            return new BigDecimal(m.getOrDefault(key, fallback).trim());
        } catch (NumberFormatException e) {
            return new BigDecimal(fallback);
        }
    }

    // -------------------------------------------------------------- helpers

    private static Date date(LocalDate d) {
        return d == null ? null : Date.valueOf(d);
    }

    private static LocalDate localDate(ResultSet rs, String col) throws SQLException {
        Date d = rs.getDate(col);
        return d == null ? null : d.toLocalDate();
    }

    private static LocalDateTime dateTime(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toLocalDateTime();
    }

    private static final RowMapper<Plan> PLAN = (rs, n) -> new Plan(rs.getLong("id"), rs.getString("name"),
            rs.getInt("min_students"), (Integer) rs.getObject("max_students"), rs.getBigDecimal("annual_price"),
            rs.getBigDecimal("extra_per_student"), rs.getBigDecimal("setup_fee"));

    private static final RowMapper<Contract> CONTRACT = (rs, n) -> new Contract(rs.getLong("school_id"),
            rs.getString("school_name"), rs.getBigDecimal("agreed_annual_price"), rs.getBigDecimal("setup_fee"),
            localDate(rs, "start_date"), localDate(rs, "end_date"), rs.getString("note"));

    private static final RowMapper<Payment> PAYMENT = (rs, n) -> new Payment(rs.getLong("id"), rs.getLong("school_id"),
            rs.getString("school_name"), rs.getBigDecimal("amount"), PaymentType.valueOf(rs.getString("type")),
            localDate(rs, "paid_on"), rs.getString("method"), rs.getString("note"), rs.getString("created_by"),
            dateTime(rs, "created_at"), dateTime(rs, "voided_at"), rs.getString("void_reason"));

    private static final RowMapper<Cost> COST = (rs, n) -> {
        BigDecimal ocpus = rs.getBigDecimal("oracle_ocpus");
        OracleSize oracle = ocpus == null ? null : new OracleSize(ocpus, rs.getBigDecimal("oracle_memory_gb"),
                rs.getBigDecimal("oracle_disk_gb"), rs.getInt("oracle_vpu"), rs.getBoolean("oracle_free_allowance"));
        return new Cost(rs.getLong("id"), rs.getString("name"), CostCategory.valueOf(rs.getString("category")),
                rs.getString("provider"), CalcMode.valueOf(rs.getString("calc_mode")), rs.getBigDecimal("amount"),
                Currency.valueOf(rs.getString("currency")), BillingCycle.valueOf(rs.getString("billing_cycle")),
                localDate(rs, "start_date"), localDate(rs, "end_date"), rs.getBoolean("covered_by_credits"), oracle,
                rs.getString("note"));
    };
}
