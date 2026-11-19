package com.school.academic;

import com.school.academic.config.SchoolIdBackfillRunner;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A board result with no school means "shown to every school". The boot backfill that moves
 * pre-tenant rows into Default School must not touch that table, or every "all schools" result
 * would turn into a school-1-only result on the next restart.
 */
public class SchoolIdBackfillRunnerTest {

    @Test
    void bootBackfillLeavesBoardResultsAlone() throws Exception {
        DataSource dataSource = Mockito.mock(DataSource.class);
        Connection connection = Mockito.mock(Connection.class);
        Statement statement = Mockito.mock(Statement.class);
        Mockito.when(dataSource.getConnection()).thenReturn(connection);
        Mockito.when(connection.createStatement()).thenReturn(statement);

        new SchoolIdBackfillRunner(dataSource).run();

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        Mockito.verify(statement, Mockito.atLeastOnce()).executeUpdate(sql.capture());
        List<String> updates = sql.getAllValues();

        assertFalse(updates.stream().anyMatch(s -> s.contains("board_results")),
                "board_results must keep school_id NULL (= all schools); got: " + updates);
        assertTrue(updates.stream().anyMatch(s -> s.startsWith("UPDATE marks ")), "marks should still be backfilled");
        assertTrue(updates.stream().anyMatch(s -> s.startsWith("UPDATE exams ")), "exams should still be backfilled");
    }
}
