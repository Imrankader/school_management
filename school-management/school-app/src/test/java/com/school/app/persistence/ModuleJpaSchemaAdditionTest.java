package com.school.app.persistence;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The monolith validates the schema at start-up and never alters it, so a new optional column has to exist
 * BEFORE validation. This one additive, repeatable step adds it (and does nothing when it is already there).
 */
public class ModuleJpaSchemaAdditionTest {

    @Test
    void addsTheColumnWithAnIdempotentStatement() throws Exception {
        DataSource ds = Mockito.mock(DataSource.class);
        Connection conn = Mockito.mock(Connection.class);
        Statement stmt = Mockito.mock(Statement.class);
        Mockito.when(ds.getConnection()).thenReturn(conn);
        Mockito.when(conn.createStatement()).thenReturn(stmt);

        ModuleJpa.addColumnIfMissing(ds, "class_schedule", "session_name", "VARCHAR(100)");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        Mockito.verify(stmt).execute(sql.capture());
        assertEquals("ALTER TABLE IF EXISTS class_schedule ADD COLUMN IF NOT EXISTS session_name VARCHAR(100)", sql.getValue());
    }

    @Test
    void aFailureIsLoggedNotThrownSoStartUpReportsTheRealSchemaProblem() throws Exception {
        DataSource ds = Mockito.mock(DataSource.class);
        Mockito.when(ds.getConnection()).thenThrow(new SQLException("database unreachable"));

        assertDoesNotThrow(() -> ModuleJpa.addColumnIfMissing(ds, "class_schedule", "session_name", "VARCHAR(100)"));
    }
}
