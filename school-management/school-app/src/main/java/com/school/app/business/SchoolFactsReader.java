package com.school.app.business;

import com.school.app.business.model.SchoolFacts;
import com.school.app.business.store.UsageStore;
import com.school.auth.entity.School;
import com.school.auth.repository.SchoolRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Puts together what is known about each school in a month: the school list (auth database), the student count
 * (student database) and the use and data size (counted by this feature). The databases are separate, so the join
 * is done here. Only numbers about a school are read, never a student's or parent's details.
 */
@Component
public class SchoolFactsReader {

    /** deletedSchools: schools that were measured once but no longer exist, and the space their data still takes. */
    public record Facts(List<SchoolFacts> schools, int deletedSchools, long deletedBytes) { }

    private static final Logger log = LoggerFactory.getLogger(SchoolFactsReader.class);

    private final SchoolRepository schoolRepository;
    private final JdbcTemplate studentDb;
    private final UsageStore usage;

    public SchoolFactsReader(SchoolRepository schoolRepository, @Qualifier("studentDataSource") DataSource studentDataSource,
                             UsageStore usage) {
        this.schoolRepository = schoolRepository;
        this.studentDb = new JdbcTemplate(studentDataSource);
        this.usage = usage;
    }

    public Facts read(YearMonth month) {
        List<School> all = new ArrayList<>(schoolRepository.findAll());
        all.sort(Comparator.comparing((School s) -> s.getName() == null ? "" : s.getName().toLowerCase()).thenComparing(School::getId));
        Map<Long, Integer> students = studentCounts();
        Map<Long, long[]> use = usage.usage(month);
        Map<Long, Integer> users = usage.activeUsers(month);
        Map<Long, Long> bytes = usage.storage(month);

        List<SchoolFacts> out = new ArrayList<>();
        Set<Long> existing = new HashSet<>();
        for (School s : all) {
            existing.add(s.getId());
            long[] u = use.getOrDefault(s.getId(), new long[]{0, 0});
            out.add(new SchoolFacts(s.getId(), s.getName(), s.isActive(),
                    s.getPlanType() == null ? null : s.getPlanType().name(), s.getSubscriptionEnd(),
                    students.getOrDefault(s.getId(), 0), u[0], u[1], users.getOrDefault(s.getId(), 0),
                    bytes.getOrDefault(s.getId(), 0L)));
        }
        int deleted = 0;
        long deletedBytes = 0;
        for (Map.Entry<Long, Long> e : bytes.entrySet()) {
            if (!existing.contains(e.getKey())) {
                deleted++;
                deletedBytes += e.getValue();
            }
        }
        return new Facts(out, deleted, deletedBytes);
    }

    /** Active students per school (is_active true or empty). If the student database cannot be read, counts are 0. */
    private Map<Long, Integer> studentCounts() {
        Map<Long, Integer> counts = new HashMap<>();
        try {
            studentDb.query("SELECT school_id, COUNT(*) AS n FROM students WHERE school_id IS NOT NULL "
                    + "AND COALESCE(is_active, true) GROUP BY school_id", rs -> {
                counts.put(rs.getLong("school_id"), rs.getInt("n"));
            });
        } catch (RuntimeException e) {
            log.warn("Could not count students for the owner pages: {}", e.getMessage());
        }
        return counts;
    }
}
