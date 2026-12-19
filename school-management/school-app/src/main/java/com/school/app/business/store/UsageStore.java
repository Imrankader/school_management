package com.school.app.business.store;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Date;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Per-school use of the app (requests, logins, active users) and the size of each school's data. */
@Repository
public class UsageStore {

    /** One day's counts for one school. */
    public record UsageCount(long schoolId, LocalDate date, long requests, long logins) { }

    /** A user seen in a month. */
    public record ActiveUser(YearMonth month, long schoolId, long userId) { }

    private static final long WHOLE_DATABASE = 0L;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public UsageStore(@Qualifier("authDataSource") DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
        this.tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    /** Adds the counts to what is stored. All of it is saved, or none of it. */
    public void add(List<UsageCount> counts, List<ActiveUser> users) {
        tx.executeWithoutResult(status -> {
            for (UsageCount c : counts) {
                jdbc.update("INSERT INTO business_usage_daily (school_id, usage_date, requests, logins) VALUES (?,?,?,?) "
                                + "ON CONFLICT (school_id, usage_date) DO UPDATE SET "
                                + "requests = business_usage_daily.requests + EXCLUDED.requests, "
                                + "logins = business_usage_daily.logins + EXCLUDED.logins",
                        c.schoolId(), Date.valueOf(c.date()), c.requests(), c.logins());
            }
            for (ActiveUser u : users) {
                jdbc.update("INSERT INTO business_active_users (usage_month, school_id, user_id) VALUES (?,?,?) "
                                + "ON CONFLICT DO NOTHING",
                        Date.valueOf(u.month().atDay(1)), u.schoolId(), u.userId());
            }
        });
    }

    /** school id to {requests, logins} for the month. */
    public Map<Long, long[]> usage(YearMonth month) {
        Map<Long, long[]> out = new HashMap<>();
        jdbc.query("SELECT school_id, SUM(requests) AS r, SUM(logins) AS l FROM business_usage_daily "
                        + "WHERE usage_date >= ? AND usage_date <= ? GROUP BY school_id",
                rs -> {
                    out.put(rs.getLong("school_id"), new long[]{rs.getLong("r"), rs.getLong("l")});
                }, Date.valueOf(month.atDay(1)), Date.valueOf(month.atEndOfMonth()));
        return out;
    }

    public Map<Long, Integer> activeUsers(YearMonth month) {
        Map<Long, Integer> out = new HashMap<>();
        jdbc.query("SELECT school_id, COUNT(*) AS n FROM business_active_users WHERE usage_month = ? GROUP BY school_id",
                rs -> {
                    out.put(rs.getLong("school_id"), rs.getInt("n"));
                }, Date.valueOf(month.atDay(1)));
        return out;
    }

    /** The first day anything was counted, if anything was. */
    public Optional<LocalDate> countingSince() {
        Date first = jdbc.queryForObject("SELECT MIN(usage_date) FROM business_usage_daily", Date.class);
        return Optional.ofNullable(first).map(Date::toLocalDate);
    }

    /** Replaces everything measured on that day with these sizes and the whole-database size. */
    public void saveStorage(LocalDate date, Map<Long, Long> bytesBySchool, long totalBytes) {
        tx.executeWithoutResult(status -> {
            jdbc.update("DELETE FROM business_storage_daily WHERE snapshot_date = ?", Date.valueOf(date));
            bytesBySchool.forEach((school, bytes) -> jdbc.update(
                    "INSERT INTO business_storage_daily (school_id, snapshot_date, data_bytes) VALUES (?,?,?)",
                    school, Date.valueOf(date), bytes));
            jdbc.update("INSERT INTO business_storage_daily (school_id, snapshot_date, data_bytes) VALUES (?,?,?)",
                    WHOLE_DATABASE, Date.valueOf(date), totalBytes);
        });
    }

    /** school id to data bytes: the latest snapshot up to the end of the month, else the earliest one there is. */
    public Map<Long, Long> storage(YearMonth month) {
        Date day = jdbc.queryForObject("SELECT MAX(snapshot_date) FROM business_storage_daily WHERE snapshot_date <= ?",
                Date.class, Date.valueOf(month.atEndOfMonth()));
        if (day == null) {
            day = jdbc.queryForObject("SELECT MIN(snapshot_date) FROM business_storage_daily", Date.class);
        }
        Map<Long, Long> out = new HashMap<>();
        if (day == null) return out;
        jdbc.query("SELECT school_id, data_bytes FROM business_storage_daily WHERE snapshot_date = ? AND school_id <> ?",
                rs -> {
                    out.put(rs.getLong("school_id"), rs.getLong("data_bytes"));
                }, day, WHOLE_DATABASE);
        return out;
    }

    /** Size of the whole database at the latest measurement, 0 when never measured. */
    public long totalDatabaseBytes() {
        List<Long> v = jdbc.queryForList("SELECT data_bytes FROM business_storage_daily WHERE school_id = ? "
                + "ORDER BY snapshot_date DESC LIMIT 1", Long.class, WHOLE_DATABASE);
        return v.isEmpty() ? 0L : v.get(0);
    }

    public boolean storageMeasuredOn(LocalDate date) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM business_storage_daily WHERE snapshot_date = ?",
                Integer.class, Date.valueOf(date));
        return n != null && n > 0;
    }
}
