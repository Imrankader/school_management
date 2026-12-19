package com.school.app.business;

import com.school.app.business.model.OraclePrices;
import com.school.app.business.oracle.OraclePriceClient;
import com.school.app.business.oracle.OraclePriceException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The client is tried against a small server on this computer, answering in the shape Oracle's public price list uses. */
class OraclePriceClientTest {

    private HttpServer server;
    private final Map<String, String> bodies = new ConcurrentHashMap<>();
    private final Map<String, Integer> statuses = new ConcurrentHashMap<>();
    private final List<String> queries = new CopyOnWriteArrayList<>();
    private final List<Map<String, List<String>>> headers = new CopyOnWriteArrayList<>();
    private volatile long delayMillis = 0;

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2027-01-05T06:30:00Z"), ZoneId.of("Asia/Kolkata"));

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/prices", this::answer);
        server.start();
        bodies.put("B93297", tiers("B93297", 0, 0.9298));
        bodies.put("B93298", tiers("B93298", 0, 0.13947));
        bodies.put("B91961", "{\"items\":[{\"partNumber\":\"B91961\",\"currencyCodeLocalizations\":[{\"currencyCode\":\"INR\",\"prices\":["
                + "{\"model\":\"PAY_AS_YOU_GO\",\"value\":2.37099,\"rangeMin\":0,\"rangeMax\":999999999999999}]}]}]}");
        bodies.put("B91962", tiers("B91962", 0, 0.158066));
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private static String tiers(String part, double free, double paid) {
        return "{\"items\":[{\"partNumber\":\"" + part + "\",\"currencyCodeLocalizations\":[{\"currencyCode\":\"INR\",\"prices\":["
                + "{\"model\":\"PAY_AS_YOU_GO\",\"value\":" + free + ",\"rangeMin\":0,\"rangeMax\":3000},"
                + "{\"model\":\"PAY_AS_YOU_GO\",\"value\":" + paid + ",\"rangeMin\":3000,\"rangeMax\":999999999999999}]}]}]}";
    }

    private void answer(HttpExchange ex) throws IOException {
        queries.add(ex.getRequestURI().getRawQuery());
        headers.add(new java.util.HashMap<>(ex.getRequestHeaders()));
        try {
            if (delayMillis > 0) Thread.sleep(delayMillis);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        String part = ex.getRequestURI().getRawQuery().replaceAll(".*partNumber=([A-Z0-9]+).*", "$1");
        byte[] body = bodies.getOrDefault(part, "{\"items\":[]}").getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        try {
            ex.sendResponseHeaders(statuses.getOrDefault(part, 200), body.length);
            ex.getResponseBody().write(body);
        } catch (IOException ignored) {
            // the client gave up
        } finally {
            ex.close();
        }
    }

    private OraclePriceClient client(long timeoutMillis) {
        return new OraclePriceClient("http://127.0.0.1:" + server.getAddress().getPort() + "/prices", timeoutMillis, CLOCK);
    }

    @Test
    void readsTheHighestTierNotTheFreeOne() {
        OraclePrices p = client(5000).fetch();
        assertThat(p.ocpuHour()).isEqualByComparingTo("0.9298");
        assertThat(p.gbHour()).isEqualByComparingTo("0.13947");
        assertThat(p.diskGbMonth()).isEqualByComparingTo("2.37099");
        assertThat(p.perfUnitMonth()).isEqualByComparingTo("0.158066");
        assertThat(p.fetchedAt()).isEqualTo(java.time.LocalDateTime.of(2027, 1, 5, 12, 0));
    }

    @Test
    void aMissingPartIsAnError() {
        bodies.put("B91962", "{\"items\":[]}");
        assertThatThrownBy(() -> client(5000).fetch()).isInstanceOf(OraclePriceException.class).hasMessageContaining("B91962");
    }

    @Test
    void aZeroPriceIsAnError() {
        bodies.put("B93297", tiers("B93297", 0, 0));
        assertThatThrownBy(() -> client(5000).fetch()).isInstanceOf(OraclePriceException.class).hasMessageContaining("B93297");
    }

    @Test
    void anAnswerThatIsNotAPriceListIsAnError() {
        bodies.put("B93298", "<html>maintenance</html>");
        assertThatThrownBy(() -> client(5000).fetch()).isInstanceOf(OraclePriceException.class);
    }

    @Test
    void http500IsAnError() {
        statuses.put("B91961", 500);
        assertThatThrownBy(() -> client(5000).fetch()).isInstanceOf(OraclePriceException.class).hasMessageContaining("500");
    }

    @Test
    void aSlowAnswerStops() {
        delayMillis = 1500;
        long started = System.currentTimeMillis();
        assertThatThrownBy(() -> client(200).fetch()).isInstanceOf(OraclePriceException.class);
        assertThat(System.currentTimeMillis() - started).isLessThan(1400);
    }

    @Test
    void nothingIsReachableAtAClosedPort() {
        OraclePriceClient c = new OraclePriceClient("http://127.0.0.1:1/prices", 500, CLOCK);
        assertThatThrownBy(c::fetch).isInstanceOf(OraclePriceException.class);
    }

    @Test
    void onlyThePartNumberAndCurrencyAreSent() {
        client(5000).fetch();
        assertThat(queries).hasSize(4);
        List<String> sorted = new ArrayList<>(queries);
        sorted.sort(String::compareTo);
        assertThat(sorted).containsExactly("partNumber=B91961&currencyCode=INR", "partNumber=B91962&currencyCode=INR",
                "partNumber=B93297&currencyCode=INR", "partNumber=B93298&currencyCode=INR");
        for (Map<String, List<String>> h : headers) {
            assertThat(h.keySet().stream().map(String::toLowerCase)).doesNotContain("authorization", "cookie");
        }
    }
}
