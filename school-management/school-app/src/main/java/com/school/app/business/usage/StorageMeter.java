package com.school.app.business.usage;

import com.school.app.business.BusinessConfig;
import com.school.app.business.store.UsageStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Measures how much data each school has: in every table with a school_id, the stored size of every column, added
 * up per school (pg_column_size, so photos are not read into memory). Tables without school_id and database
 * overhead belong to nobody; the whole-database size is kept next to the school figures. One database that cannot
 * be measured does not stop the others.
 */
@Component
public class StorageMeter {

    /** complete: every database and table was measured. failed: short names of databases with a problem. */
    public record StorageResult(boolean complete, List<String> failed) { }

    private static final Logger log = LoggerFactory.getLogger(StorageMeter.class);
    private static final int QUERY_SECONDS = 20;

    private static final String SCHOOL_TABLE_COLUMNS =
            "SELECT c.table_name, c.column_name FROM information_schema.columns c "
                    + "JOIN information_schema.tables t ON t.table_schema = c.table_schema AND t.table_name = c.table_name "
                    + "WHERE c.table_schema = 'public' AND t.table_type = 'BASE TABLE' "
                    + "AND c.table_name NOT LIKE 'business\\_%' "
                    + "AND c.table_name IN (SELECT table_name FROM information_schema.columns "
                    + "WHERE table_schema = 'public' AND column_name = 'school_id') "
                    + "ORDER BY c.table_name, c.ordinal_position";

    private volatile boolean lastComplete = true;
    private final Map<String, DataSource> dataSources;
    private final UsageStore store;
    private final Clock clock;

    @Autowired
    public StorageMeter(Map<String, DataSource> dataSources, UsageStore store, @Qualifier("businessClock") Clock clock) {
        this.dataSources = dataSources;
        this.store = store;
        this.clock = clock;
    }

    /** False when the latest measurement since this application started could not read every database. */
    public boolean lastComplete() {
        return lastComplete;
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), BusinessConfig.ZONE);
    }

    /** Measures when nothing was measured today. Never throws; a problem is logged. */
    public synchronized void measureIfNeeded() {
        try {
            if (!store.storageMeasuredOn(today())) measureNow();
        } catch (RuntimeException e) {
            log.warn("Could not measure school data sizes: {}", e.getMessage());
        }
    }

    /** Measures every database now and stores the result for today, replacing an earlier measurement of today. */
    public synchronized StorageResult measureNow() {
        Map<Long, Long> bySchool = new TreeMap<>();
        long total = 0;
        List<String> failed = new ArrayList<>();
        for (Map.Entry<String, DataSource> entry : new TreeMap<>(dataSources).entrySet()) {
            String name = shortName(entry.getKey());
            try (Connection conn = entry.getValue().getConnection()) {
                total += databaseSize(conn);
                if (!measureTables(conn, bySchool)) failed.add(name);
            } catch (SQLException | RuntimeException e) {
                log.warn("Could not measure database '{}': {}", name, e.getMessage());
                failed.add(name);
            }
        }
        store.saveStorage(today(), bySchool, total);
        lastComplete = failed.isEmpty();
        return new StorageResult(failed.isEmpty(), failed);
    }

    private static String shortName(String beanName) {
        return beanName.endsWith("DataSource") ? beanName.substring(0, beanName.length() - "DataSource".length()) : beanName;
    }

    private static long databaseSize(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery("SELECT pg_database_size(current_database())")) {
            return rs.next() ? rs.getLong(1) : 0L;
        }
    }

    /** Adds every school's bytes into bySchool. False when any table could not be measured. */
    private static boolean measureTables(Connection conn, Map<Long, Long> bySchool) throws SQLException {
        Map<String, List<String>> columns = new LinkedHashMap<>();
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(SCHOOL_TABLE_COLUMNS)) {
            while (rs.next()) {
                columns.computeIfAbsent(rs.getString(1), k -> new ArrayList<>()).add(rs.getString(2));
            }
        }
        boolean allOk = true;
        for (Map.Entry<String, List<String>> table : columns.entrySet()) {
            StringBuilder sum = new StringBuilder();
            for (String column : table.getValue()) {
                if (sum.length() > 0) sum.append(" + ");
                sum.append("COALESCE(pg_column_size(").append(quote(column)).append("),0)");
            }
            String sql = "SELECT school_id, SUM(" + sum + ") FROM " + quote(table.getKey())
                    + " WHERE school_id IS NOT NULL GROUP BY school_id";
            try (Statement st = conn.createStatement()) {
                st.setQueryTimeout(QUERY_SECONDS);
                try (ResultSet rs = st.executeQuery(sql)) {
                    while (rs.next()) {
                        long school = rs.getLong(1);
                        if (school > 0) bySchool.merge(school, rs.getLong(2), Long::sum);
                    }
                }
            } catch (SQLException e) {
                log.warn("Could not measure table '{}': {}", table.getKey(), e.getMessage());
                allOk = false;
            }
        }
        return allOk;
    }

    private static String quote(String identifier) {
        return "\"" + identifier.replace("\"", "\"\"") + "\"";
    }
}
