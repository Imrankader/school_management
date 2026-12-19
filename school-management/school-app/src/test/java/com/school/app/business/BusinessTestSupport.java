package com.school.app.business;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Test helper: gives every test an empty set of business_* tables with the starting values in place.
 * Refuses to touch anything that is not a database on this computer.
 */
final class BusinessTestSupport {

    private BusinessTestSupport() { }

    static void reset(DataSource auth) {
        try (Connection conn = auth.getConnection()) {
            String url = conn.getMetaData().getURL();
            if (url == null || !(url.contains("//localhost") || url.contains("//127.0.0.1"))) {
                throw new IllegalStateException("Refusing to reset business tables on a database that is not local: " + url);
            }
            runSchema(conn);
            List<String> tables = new ArrayList<>();
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT tablename FROM pg_tables WHERE schemaname = 'public' AND tablename LIKE 'business\\_%'")) {
                while (rs.next()) tables.add(rs.getString(1));
            }
            try (Statement st = conn.createStatement()) {
                st.execute("TRUNCATE " + String.join(", ", tables) + " RESTART IDENTITY CASCADE");
            }
            runSchema(conn);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Runs the schema and seed statements once more, as a second application start would. */
    static void runSchema(DataSource auth) {
        try (Connection conn = auth.getConnection()) {
            runSchema(conn);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void runSchema(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            for (String sql : BusinessSchema.statements()) st.execute(sql);
        }
    }
}
