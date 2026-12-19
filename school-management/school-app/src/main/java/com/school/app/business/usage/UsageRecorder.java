package com.school.app.business.usage;

import com.school.app.business.BusinessConfig;
import com.school.app.business.store.UsageStore;
import com.school.app.business.store.UsageStore.ActiveUser;
import com.school.app.business.store.UsageStore.UsageCount;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Counts each school's requests and logins in memory, and writes them out in batches. There is no timer, so the
 * database can still sleep: a save is started on the back of a request, at most once every five minutes, on one
 * background thread. A failed save keeps the counts for the next try, and nothing here ever throws to the caller.
 */
@Component
public class UsageRecorder {

    /** Where counts are saved. */
    public interface Sink {
        void add(List<UsageCount> counts, List<ActiveUser> users);
    }

    private record DayKey(long schoolId, LocalDate date) { }

    private static final Logger log = LoggerFactory.getLogger(UsageRecorder.class);
    private static final long SAVE_EVERY_MILLIS = 5 * 60 * 1000L;

    private final Sink sink;
    private final Clock clock;
    private final Executor executor;
    private final ExecutorService ownedExecutor;

    private final ConcurrentHashMap<DayKey, long[]> counts = new ConcurrentHashMap<>();
    private final Set<ActiveUser> pendingUsers = ConcurrentHashMap.newKeySet();
    private final Set<ActiveUser> savedUsers = ConcurrentHashMap.newKeySet();
    private final AtomicLong lastSaveStarted;
    private final Object saveLock = new Object();

    @Autowired
    public UsageRecorder(UsageStore store, @Qualifier("businessClock") Clock clock) {
        this(store::add, clock, Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "business-usage-save");
            t.setDaemon(true);
            return t;
        }), true);
    }

    /** For tests: the sink and the way a save is started are given. */
    public UsageRecorder(Sink sink, Clock clock, Executor executor) {
        this(sink, clock, executor, false);
    }

    private UsageRecorder(Sink sink, Clock clock, Executor executor, boolean owned) {
        this.sink = sink;
        this.clock = clock;
        this.executor = executor;
        this.ownedExecutor = owned ? (ExecutorService) executor : null;
        this.lastSaveStarted = new AtomicLong(clock.millis());
    }

    public void request(long schoolId, long userId) {
        try {
            add(schoolId, userId, 1, 0);
            startSaveWhenDue();
        } catch (RuntimeException e) {
            log.debug("Could not count a request: {}", e.getMessage());
        }
    }

    public void login(long schoolId, long userId) {
        try {
            add(schoolId, userId, 0, 1);
            startSaveWhenDue();
        } catch (RuntimeException e) {
            log.debug("Could not count a login: {}", e.getMessage());
        }
    }

    private void add(long schoolId, long userId, long requests, long logins) {
        LocalDate today = LocalDate.ofInstant(clock.instant(), BusinessConfig.ZONE);
        counts.compute(new DayKey(schoolId, today), (k, v) -> {
            long[] a = v == null ? new long[2] : v;
            a[0] += requests;
            a[1] += logins;
            return a;
        });
        ActiveUser user = new ActiveUser(YearMonth.from(today), schoolId, userId);
        if (!savedUsers.contains(user)) pendingUsers.add(user);
    }

    private void startSaveWhenDue() {
        long now = clock.millis();
        long last = lastSaveStarted.get();
        if (now - last >= SAVE_EVERY_MILLIS && lastSaveStarted.compareAndSet(last, now)) {
            try {
                executor.execute(this::flushNow);
            } catch (RuntimeException e) {
                log.debug("Could not start a usage save: {}", e.getMessage());
            }
        }
    }

    /** Writes what has been counted. On failure the counts stay for the next try. Never throws. */
    public void flushNow() {
        synchronized (saveLock) {
            List<UsageCount> batch = new ArrayList<>();
            for (DayKey key : new ArrayList<>(counts.keySet())) {
                long[] v = counts.remove(key);
                if (v != null) batch.add(new UsageCount(key.schoolId(), key.date(), v[0], v[1]));
            }
            List<ActiveUser> users = new ArrayList<>();
            for (ActiveUser u : new ArrayList<>(pendingUsers)) {
                if (pendingUsers.remove(u) && !savedUsers.contains(u)) users.add(u); // may have been re-added by a request racing a save
            }
            if (batch.isEmpty() && users.isEmpty()) return;
            try {
                sink.add(batch, users);
                savedUsers.addAll(users);
                YearMonth thisMonth = YearMonth.from(LocalDate.ofInstant(clock.instant(), BusinessConfig.ZONE));
                savedUsers.removeIf(u -> !u.month().equals(thisMonth));
            } catch (RuntimeException e) {
                for (UsageCount c : batch) {
                    counts.compute(new DayKey(c.schoolId(), c.date()), (k, v) -> {
                        long[] a = v == null ? new long[2] : v;
                        a[0] += c.requests();
                        a[1] += c.logins();
                        return a;
                    });
                }
                pendingUsers.addAll(users);
                log.warn("Could not save usage counts, will try again later: {}", e.getMessage());
            }
        }
    }

    @PreDestroy
    void shutdown() {
        flushNow();
        if (ownedExecutor != null) ownedExecutor.shutdown();
    }
}
