package com.school.app.business;

import com.school.app.business.store.UsageStore;
import com.school.app.business.usage.StorageMeter;
import com.school.app.business.usage.StorageMeter.StorageResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;

import javax.sql.DataSource;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/** Measures a scratch table in the student database, so the real tables are not touched. */
@SpringBootTest
class StorageMeterTest {

    private static final long SMALL_SCHOOL = 987_001L;
    private static final long BIG_SCHOOL = 987_002L;

    @Autowired StorageMeter meter;
    @Autowired UsageStore usage;
    @Autowired Map<String, DataSource> dataSources;
    @Autowired @Qualifier("authDataSource") DataSource auth;
    @Autowired @Qualifier("studentDataSource") DataSource student;
    @Autowired @Qualifier("businessClock") Clock clock;

    private final YearMonth month = YearMonth.now(BusinessConfig.ZONE);

    @BeforeEach
    void setUp() throws SQLException {
        BusinessTestSupport.reset(auth);
        run("DROP TABLE IF EXISTS zz_business_meter_test");
        run("CREATE TABLE zz_business_meter_test (id BIGSERIAL PRIMARY KEY, school_id BIGINT, payload BYTEA, note VARCHAR(50))");
        insert(SMALL_SCHOOL, 1_000);
        insert(BIG_SCHOOL, 100_000);
    }

    @AfterEach
    void tearDown() throws SQLException {
        run("DROP TABLE IF EXISTS zz_business_meter_test");
        BusinessTestSupport.reset(auth);
    }

    private void run(String sql) throws SQLException {
        try (Connection c = student.getConnection(); Statement s = c.createStatement()) {
            s.execute(sql);
        }
    }

    private void insert(long school, int bytes) throws SQLException {
        byte[] data = new byte[bytes];
        new Random(school).nextBytes(data); // random bytes do not compress, so the stored size is the real size
        try (Connection c = student.getConnection();
             PreparedStatement ps = c.prepareStatement("INSERT INTO zz_business_meter_test (school_id, payload, note) VALUES (?,?,?)")) {
            ps.setLong(1, school);
            ps.setBytes(2, data);
            ps.setString(3, "x");
            ps.executeUpdate();
        }
    }

    @Test
    void aSchoolWithABiggerPhotoHasMoreBytes() {
        StorageResult result = meter.measureNow();
        assertThat(result.complete()).isTrue();
        Map<Long, Long> bytes = usage.storage(month);
        assertThat(bytes.get(BIG_SCHOOL)).isGreaterThan(bytes.get(SMALL_SCHOOL) + 90_000);
        assertThat(bytes.get(SMALL_SCHOOL)).isBetween(1_000L, 1_200L);
        assertThat(usage.totalDatabaseBytes()).isGreaterThan(bytes.values().stream().mapToLong(Long::longValue).sum());
    }

    @Test
    void oneBrokenDatabaseStillGivesTheOthers() {
        Map<String, DataSource> withBroken = new LinkedHashMap<>(dataSources);
        withBroken.put("feeDataSource", brokenDataSource());
        StorageResult result = new StorageMeter(withBroken, usage, clock).measureNow();
        assertThat(result.complete()).isFalse();
        assertThat(result.failed()).containsExactly("fee");
        assertThat(usage.storage(month)).containsKey(BIG_SCHOOL);
    }

    @Test
    void measuringHappensOncePerDayUnlessAskedAgain() throws SQLException {
        meter.measureIfNeeded();
        assertThat(usage.storageMeasuredOn(LocalDate.now(BusinessConfig.ZONE))).isTrue();
        long before = usage.storage(month).get(BIG_SCHOOL);
        insert(BIG_SCHOOL, 100_000);
        meter.measureIfNeeded();
        assertThat(usage.storage(month).get(BIG_SCHOOL)).isEqualTo(before);
        meter.measureNow();
        assertThat(usage.storage(month).get(BIG_SCHOOL)).isGreaterThan(before + 90_000);
    }

    private static DataSource brokenDataSource() {
        return (DataSource) Proxy.newProxyInstance(StorageMeterTest.class.getClassLoader(), new Class<?>[]{DataSource.class},
                (proxy, method, args) -> {
                    throw new SQLException("this database is down");
                });
    }
}
