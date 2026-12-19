package com.school.app.business.oracle;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.school.app.business.model.OraclePrices;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;

import com.school.app.business.BusinessConfig;

/**
 * Reads Oracle's public price list (in INR) for the four parts the server price is made of. Only the part number
 * and the currency are sent: nothing about the owner or the schools. Anything odd (a missing part, a price that is
 * not above zero, a slow or failing answer) is an error, so the caller keeps the prices it already has.
 */
@Component
public class OraclePriceClient {

    static final String OCPU = "B93297";
    static final String MEMORY = "B93298";
    static final String DISK = "B91961";
    static final String PERFORMANCE = "B91962";

    private final String baseUrl;
    private final Duration timeout;
    private final Clock clock;
    private final HttpClient http;
    private final ObjectMapper mapper = new ObjectMapper();

    @Autowired
    public OraclePriceClient(
            @Value("${business.oracle.price-url:https://apexapps.oracle.com/pls/apex/cetools/api/v1/products/}") String baseUrl,
            @Value("${business.oracle.timeout-ms:10000}") long timeoutMillis,
            @Qualifier("businessClock") Clock clock) {
        this.baseUrl = baseUrl;
        this.timeout = Duration.ofMillis(timeoutMillis);
        this.clock = clock;
        this.http = HttpClient.newBuilder().connectTimeout(timeout).build();
    }

    public OraclePrices fetch() {
        return new OraclePrices(price(OCPU), price(MEMORY), price(DISK), price(PERFORMANCE),
                LocalDateTime.now(clock.withZone(BusinessConfig.ZONE)).withNano(0));
    }

    private BigDecimal price(String part) {
        URI uri = URI.create(baseUrl + (baseUrl.contains("?") ? "&" : "?") + "partNumber=" + part + "&currencyCode=INR");
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(timeout).header("Accept", "application/json").GET().build();
        String body;
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new OraclePriceException("Oracle's price list answered with status " + response.statusCode() + " for " + part + ".");
            }
            body = response.body();
        } catch (IOException e) {
            throw new OraclePriceException("Oracle's price list could not be reached in time (" + part + ").", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new OraclePriceException("Reading Oracle's price list was interrupted.", e);
        }
        return parse(part, body);
    }

    private BigDecimal parse(String part, String body) {
        JsonNode root;
        try {
            root = mapper.readTree(body);
        } catch (IOException e) {
            throw new OraclePriceException("Oracle's price list gave an answer that is not readable for " + part + ".", e);
        }
        JsonNode prices = root == null ? null : root.path("items").path(0).path("currencyCodeLocalizations").path(0).path("prices");
        if (prices == null || !prices.isArray() || prices.isEmpty()) {
            throw new OraclePriceException("Oracle's price list has no INR price for " + part + ".");
        }
        JsonNode best = null;
        for (JsonNode p : prices) {
            if (!"PAY_AS_YOU_GO".equals(p.path("model").asText())) continue;
            if (best == null || p.path("rangeMin").asDouble() > best.path("rangeMin").asDouble()) best = p;
        }
        if (best == null) {
            throw new OraclePriceException("Oracle's price list has no pay-as-you-go price for " + part + ".");
        }
        BigDecimal value = best.path("value").isNumber() ? best.path("value").decimalValue() : BigDecimal.ZERO;
        if (value.signum() <= 0) {
            throw new OraclePriceException("Oracle's price list gave a price of zero for " + part + ", which is not believable.");
        }
        return value;
    }
}
