package com.school.app.business;

import com.school.app.business.store.UsageStore.ActiveUser;
import com.school.app.business.store.UsageStore.UsageCount;
import com.school.app.business.usage.UsageRecorder;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class UsageRecorderTest {

    /** A clock the test moves by hand. */
    static class MovableClock extends Clock {
        private volatile Instant now;
        MovableClock(String iso) { this.now = Instant.parse(iso); }
        void advance(Duration d) { now = now.plus(d); }
        void set(String iso) { now = Instant.parse(iso); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    /** Keeps what it is given, and can be told to fail. */
    static class FakeSink implements UsageRecorder.Sink {
        final AtomicInteger calls = new AtomicInteger();
        volatile boolean failing;
        final List<UsageCount> counts = new ArrayList<>();
        final List<ActiveUser> users = new ArrayList<>();

        @Override
        public synchronized void add(List<UsageCount> c, List<ActiveUser> u) {
            calls.incrementAndGet();
            if (failing) throw new IllegalStateException("database is asleep");
            counts.addAll(c);
            users.addAll(u);
        }

        synchronized long requests(long school) {
            return counts.stream().filter(c -> c.schoolId() == school).mapToLong(UsageCount::requests).sum();
        }

        synchronized long logins(long school) {
            return counts.stream().filter(c -> c.schoolId() == school).mapToLong(UsageCount::logins).sum();
        }
    }

    private static UsageRecorder recorder(FakeSink sink, MovableClock clock) {
        return new UsageRecorder(sink, clock, Runnable::run);
    }

    @Test
    void countsAreKeptWhenSavingFails() {
        FakeSink sink = new FakeSink();
        UsageRecorder r = recorder(sink, new MovableClock("2026-12-19T06:00:00Z"));
        r.request(1, 10);
        r.request(1, 10);
        sink.failing = true;
        r.flushNow(); // must not throw
        assertThat(sink.requests(1)).isZero();
        sink.failing = false;
        r.request(1, 10);
        r.flushNow();
        assertThat(sink.requests(1)).isEqualTo(3);
        assertThat(sink.users).hasSize(1);
    }

    @Test
    void savesAtMostOnceEveryFiveMinutes() {
        FakeSink sink = new FakeSink();
        MovableClock clock = new MovableClock("2026-12-19T06:00:00Z");
        UsageRecorder r = recorder(sink, clock);
        r.request(1, 10);
        clock.advance(Duration.ofSeconds(299));
        r.request(1, 10);
        assertThat(sink.calls.get()).isZero();
        clock.advance(Duration.ofSeconds(1));
        r.request(1, 10);
        assertThat(sink.calls.get()).isEqualTo(1);
        assertThat(sink.requests(1)).isEqualTo(3);
        r.request(1, 10);
        r.request(1, 10);
        assertThat(sink.calls.get()).isEqualTo(1);
        clock.advance(Duration.ofMinutes(5));
        r.request(1, 10);
        assertThat(sink.calls.get()).isEqualTo(2);
        assertThat(sink.requests(1)).isEqualTo(6);
    }

    @Test
    void aFailedSaveDoesNotBreakTheRequestAndIsTriedAgainLater() {
        FakeSink sink = new FakeSink();
        sink.failing = true;
        MovableClock clock = new MovableClock("2026-12-19T06:00:00Z");
        UsageRecorder r = recorder(sink, clock);
        clock.advance(Duration.ofMinutes(5));
        r.request(1, 10); // triggers a save that fails: must not throw
        sink.failing = false;
        clock.advance(Duration.ofMinutes(5));
        r.request(1, 10);
        assertThat(sink.requests(1)).isEqualTo(2);
    }

    @Test
    void aDayChangeInIndiaGoesToTheRightDay() {
        FakeSink sink = new FakeSink();
        MovableClock clock = new MovableClock("2026-12-19T18:29:00Z");
        UsageRecorder r = recorder(sink, clock);
        r.request(1, 10);
        clock.set("2026-12-19T18:31:00Z");
        r.request(1, 10);
        r.flushNow();
        Map<LocalDate, Long> byDay = new TreeMap<>();
        sink.counts.forEach(c -> byDay.merge(c.date(), c.requests(), Long::sum));
        assertThat(byDay).containsOnly(Map.entry(LocalDate.of(2026, 12, 19), 1L), Map.entry(LocalDate.of(2026, 12, 20), 1L));
    }

    @Test
    void loginsAreCountedAndAnActiveUserIsSavedOncePerMonth() {
        FakeSink sink = new FakeSink();
        UsageRecorder r = recorder(sink, new MovableClock("2026-12-19T06:00:00Z"));
        r.login(1, 10);
        r.request(1, 10);
        r.request(1, 10);
        r.flushNow();
        assertThat(sink.logins(1)).isEqualTo(1);
        assertThat(sink.users).hasSize(1);
        r.request(1, 10);
        r.flushNow();
        assertThat(sink.users).hasSize(1);
        assertThat(sink.requests(1)).isEqualTo(3);
    }

    @Test
    void thousandParallelRequestsCountAsThousandEvenWhileSaving() throws Exception {
        FakeSink sink = new FakeSink();
        UsageRecorder r = recorder(sink, new MovableClock("2026-12-19T06:00:00Z"));
        int threads = 8;
        CountDownLatch go = new CountDownLatch(1);
        List<Thread> all = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            Thread th = new Thread(() -> {
                try { go.await(); } catch (InterruptedException e) { return; }
                for (int i = 0; i < 125; i++) {
                    r.request(1, 10 + (i % 3));
                    if (i % 20 == 0) r.flushNow();
                }
            });
            all.add(th);
            th.start();
        }
        go.countDown();
        for (Thread th : all) th.join();
        r.flushNow();
        assertThat(sink.requests(1)).isEqualTo(1000);
        assertThat(sink.users).hasSize(3);
    }
}
