package com.school.app.business;

import com.fasterxml.jackson.databind.JsonNode;
import com.school.auth.entity.AuditLogEntry;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BusinessApiTest extends BusinessApiTestBase {

    private static final String BASE = "/api/business";

    private String thisMonth() {
        return YearMonth.now(BusinessConfig.ZONE).toString();
    }

    private String firstOfThisMonth() {
        return YearMonth.now(BusinessConfig.ZONE).atDay(1).toString();
    }

    private List<String> adviceCodes(JsonNode overview) {
        List<String> codes = new ArrayList<>();
        overview.get("advice").forEach(a -> codes.add(a.get("code").asText()));
        return codes;
    }

    @Test
    void everythingOpensWhenNothingIsEntered() throws Exception {
        for (String url : allReadUrls()) {
            assertThat(getAs(url, 200).get("success").asBoolean()).as(url).isTrue();
        }
        JsonNode overview = getData(BASE + "/overview");
        assertThat(overview.get("earned").asDouble()).isZero();
        assertThat(overview.get("cost").asDouble()).isZero();
        assertThat(overview.get("breakEvenSchools").asInt()).isZero();
        assertThat(overview.get("hasCosts").asBoolean()).isFalse();
        assertThat(overview.get("trend")).hasSize(12);
        assertThat(adviceCodes(overview)).contains("NO_COSTS");
        JsonNode me = getData(BASE + "/me");
        assertThat(me.get("email").asText()).isEqualTo(OWNER_EMAIL);
    }

    @Test
    void aFullMonthAddsUp() throws Exception {
        setContract(schoolA, "18000", "0", firstOfThisMonth(), null);
        addCost("Server", "SERVER", "MONTHLY", "1000", firstOfThisMonth(), null, 200);

        JsonNode overview = getData(BASE + "/overview?month=" + thisMonth());
        assertThat(overview.get("earned").asDouble()).isEqualTo(1500.0);
        assertThat(overview.get("cost").asDouble()).isEqualTo(1000.0);
        assertThat(overview.get("profit").asDouble()).isEqualTo(500.0);
        assertThat(overview.get("marginPercent").asDouble()).isEqualTo(33.33);
        assertThat(overview.get("hasCosts").asBoolean()).isTrue();
        assertThat(overview.get("trend")).hasSize(12);
        assertThat(overview.get("trend").get(11).get("month").asText()).isEqualTo(thisMonth());
        assertThat(overview.get("trend").get(11).get("earned").asDouble()).isEqualTo(1500.0);
        assertThat(overview.get("costByCategory").get(0).get("category").asText()).isEqualTo("SERVER");
        assertThat(overview.get("year").get("label").asText()).matches("\\d{4}-\\d{2}");

        JsonNode schools = getData(BASE + "/schools?month=" + thisMonth());
        double shares = 0;
        for (JsonNode s : schools.get("schools")) shares += s.get("costShare").asDouble();
        assertThat(shares).isEqualTo(1000.0);
        JsonNode a = row(schools, schoolA.getId());
        assertThat(a.get("earned").asDouble()).isEqualTo(1500.0);
        assertThat(a.get("status").asText()).isIn("PROFIT", "LOSS");
        assertThat(row(schools, schoolB.getId()).get("status").asText()).isEqualTo("NO_PRICE");
    }

    @Test
    void theSuggestedPriceComesFromRealCostsByStudentsAndAOneTimeCostDoesNotMoveIt() throws Exception {
        // other local schools may share the cost too, so the expected figures are worked out from the answer itself
        for (int i = 0; i < 3; i++) addStudent(schoolA, "S" + i, null);
        addStudent(schoolB, "S", null);
        JsonNode empty = row(getData(BASE + "/schools"), schoolA.getId());
        assertThat(empty.get("suggestedPrice").isNull()).isTrue(); // no cost entered: nothing is invented

        addCost("Server", "SERVER", "MONTHLY", "90000", firstOfThisMonth(), null, 200);
        JsonNode data = getData(BASE + "/schools");
        int students = 0;
        for (JsonNode s : data.get("schools")) if (s.get("active").asBoolean()) students += s.get("students").asInt();
        JsonNode a = row(data, schoolA.getId());
        double yearly = 90000.0 * 12 * 3 / students;
        assertThat(a.get("yearlyCost").asDouble()).isCloseTo(yearly, org.assertj.core.data.Offset.offset(0.02));
        assertThat(a.get("suggestedPrice").asDouble()).isEqualTo(Math.ceil(yearly / 0.6 / 500) * 500);
        assertThat(a.has("planPrice")).isFalse();

        addCost("Logo", "OTHER", "ONE_TIME", "250000", firstOfThisMonth(), null, 200);
        JsonNode after = row(getData(BASE + "/schools"), schoolA.getId());
        assertThat(after.get("suggestedPrice").asDouble()).isEqualTo(a.get("suggestedPrice").asDouble());
        assertThat(after.get("costShare").asDouble()).isGreaterThan(a.get("costShare").asDouble());
        getAs(BASE + "/plans", 404);
    }

    @Test
    void suspendedOwnerIsLockedOutAtOnce() throws Exception {
        getAs(BASE + "/me", 200);
        owner.setStatus("SUSPENDED");
        userRepository.save(owner);
        getAs(BASE + "/me", 403);
        getAs(BASE + "/overview", 403);
    }

    @Test
    void paymentsOfADeletedSchoolStillCount() throws Exception {
        setContract(schoolA, "18000", "0", firstOfThisMonth(), null);
        addPayment(schoolA, "500", "SUBSCRIPTION", today().toString(), 200);
        JsonNode before = getData(BASE + "/overview?month=" + thisMonth());
        assertThat(before.get("received").asDouble()).isEqualTo(500.0);

        schoolRepository.delete(schoolA);

        JsonNode after = getData(BASE + "/overview?month=" + thisMonth());
        assertThat(after.get("received").asDouble()).isEqualTo(500.0);
        assertThat(after.get("earned").asDouble()).isEqualTo(1500.0);
        JsonNode schools = getData(BASE + "/schools?month=" + thisMonth());
        assertThat(row(schools, schoolA.getId())).isNull();
        assertThat(schools.get("deletedContracts")).hasSize(1);
        JsonNode payments = getData(BASE + "/payments");
        assertThat(payments.toString()).contains(SCHOOL_PREFIX + "A");
        // a deleted school can still have its contract ended
        putJson(BASE + "/schools/" + schoolA.getId() + "/contract",
                "{\"agreedAnnualPrice\":18000,\"setupFee\":0,\"startDate\":\"" + firstOfThisMonth() + "\",\"endDate\":\""
                        + firstOfThisMonth() + "\"}", 200);
    }

    @Test
    void moveToOracleEndsOldCostsTheDayBefore() throws Exception {
        long a = addCost("Old server", "SERVER", "MONTHLY", "1000", "2026-01-01", null, 200).get("data").get("id").asLong();
        long b = addCost("Old database", "DATABASE", "MONTHLY", "500", "2026-02-01", null, 200).get("data").get("id").asLong();
        postJson(BASE + "/costs/move-to-oracle", "{\"date\":\"2027-03-01\",\"ocpus\":2,\"memoryGb\":12,\"diskGb\":50,\"vpu\":10,"
                + "\"freeAllowance\":true,\"endCostIds\":[" + a + "," + b + "]}", 200);
        JsonNode costs = getData(BASE + "/costs?month=2027-03").get("costs");
        boolean oracle = false;
        for (JsonNode c : costs) {
            if (c.get("id").asLong() == a || c.get("id").asLong() == b) {
                assertThat(c.get("endDate").asText()).isEqualTo("2027-02-28");
            }
            if ("ORACLE".equals(c.get("calcMode").asText())) {
                oracle = true;
                assertThat(c.get("startDate").asText()).isEqualTo("2027-03-01");
                assertThat(c.get("provider").asText()).isEqualTo("Oracle");
            }
        }
        assertThat(oracle).isTrue();
        // an old month keeps its old figure
        JsonNode february = getData(BASE + "/costs?month=2027-02");
        assertThat(february.get("total").asDouble()).isEqualTo(1500.0);
    }

    @Test
    void moveToOracleChangesNothingWhenOneCostIdIsWrong() throws Exception {
        long a = addCost("Old server", "SERVER", "MONTHLY", "1000", "2026-01-01", null, 200).get("data").get("id").asLong();
        postJson(BASE + "/costs/move-to-oracle", "{\"date\":\"2027-03-01\",\"ocpus\":2,\"memoryGb\":12,\"diskGb\":50,\"vpu\":10,"
                + "\"freeAllowance\":false,\"endCostIds\":[" + a + ",987654321]}", 404);
        JsonNode costs = getData(BASE + "/costs?month=2027-03").get("costs");
        assertThat(costs).hasSize(1);
        assertThat(costs.get(0).get("endDate").isNull()).isTrue();
    }

    @Test
    void failedPriceRefreshKeepsOldPrices() throws Exception {
        JsonNode before = getData(BASE + "/oracle-prices");
        JsonNode result = postJson(BASE + "/oracle-prices/refresh", "", 200).get("data");
        assertThat(result.get("updated").asBoolean()).isFalse();
        assertThat(result.get("message").asText()).isNotBlank();
        assertThat(result.get("prices").get("ocpuHour").asDouble()).isEqualTo(before.get("ocpuHour").asDouble());
        assertThat(getData(BASE + "/oracle-prices").get("ocpuHour").asDouble()).isEqualTo(0.9298);
    }

    @Test
    void noPersonalDataInAnyAnswer() throws Exception {
        addStudent(schoolA, "Zyx Private", "9999912345");
        setContract(schoolA, "18000", "0", firstOfThisMonth(), null);
        addPayment(schoolA, "500", "SUBSCRIPTION", today().toString(), 200);
        addCost("Server", "SERVER", "MONTHLY", "1000", firstOfThisMonth(), null, 200);
        List<String> urls = new ArrayList<>(allReadUrls());
        urls.add(BASE + "/schools?month=" + thisMonth());
        urls.add(BASE + "/overview?month=" + thisMonth());
        for (String url : urls) {
            String body = getAs(url, 200).toString();
            assertThat(body).as(url).doesNotContain("Zyx Private").doesNotContain("9999912345");
        }
        JsonNode schools = getData(BASE + "/schools?month=" + thisMonth());
        assertThat(row(schools, schoolA.getId()).get("students").asInt()).isEqualTo(1);
    }

    @Test
    void auditRowsAreWrittenWithoutASchool() throws Exception {
        setContract(schoolA, "18000", "0", firstOfThisMonth(), null);
        long paymentId = addPayment(schoolA, "500", "SUBSCRIPTION", today().toString(), 200).get("data").get("id").asLong();
        postJson(BASE + "/payments/" + paymentId + "/void", "{\"reason\":\"entered twice\"}", 200);
        long costId = addCost("Server", "SERVER", "MONTHLY", "1000", firstOfThisMonth(), null, 200).get("data").get("id").asLong();
        putJson(BASE + "/costs/" + costId + "/bills/" + thisMonth(), "{\"amount\":900,\"currency\":\"INR\",\"note\":\"invoice\"}", 200);

        List<AuditLogEntry> mine = auditLogRepository.findAll().stream()
                .filter(a -> OWNER_EMAIL.equals(a.getActorEmail())).toList();
        assertThat(mine).extracting(AuditLogEntry::getAction)
                .contains("CONTRACT_SAVED", "PAYMENT_ADDED", "PAYMENT_VOIDED", "COST_SAVED", "COST_BILL_SAVED");
        assertThat(mine).allSatisfy(a -> {
            assertThat(a.getSchoolId()).isNull();
            assertThat(a.getDetails() == null ? 0 : a.getDetails().length()).isLessThanOrEqualTo(255);
        });
    }

    @Test
    void aRealBillReplacesTheEstimate() throws Exception {
        long costId = addCost("Server", "SERVER", "MONTHLY", "1000", firstOfThisMonth(), null, 200).get("data").get("id").asLong();
        putJson(BASE + "/costs/" + costId + "/bills/" + thisMonth(), "{\"amount\":1234.5,\"currency\":\"INR\"}", 200);
        JsonNode costs = getData(BASE + "/costs?month=" + thisMonth());
        assertThat(costs.get("total").asDouble()).isEqualTo(1234.5);
        assertThat(costs.get("costs").get(0).get("realBill").asBoolean()).isTrue();
        deleteAs(BASE + "/costs/" + costId + "/bills/" + thisMonth(), 200);
        assertThat(getData(BASE + "/costs?month=" + thisMonth()).get("total").asDouble()).isEqualTo(1000.0);
        deleteAs(BASE + "/costs/" + costId + "/bills/" + thisMonth(), 404);
    }

    @Test
    void projectionAndSettingsRoundTrip() throws Exception {
        JsonNode projection = getData(BASE + "/projection?schools=10,25,50");
        assertThat(projection.get("rows")).hasSize(3);
        assertThat(projection.get("schoolsPerServer").asInt()).isEqualTo(50);
        JsonNode settings = getData(BASE + "/settings");
        putJson(BASE + "/settings", settings.toString(), 200);
        assertThat(getData(BASE + "/settings").toString()).isEqualTo(settings.toString());
    }

    @Test
    void measuringNowAnswersWithoutError() throws Exception {
        JsonNode result = postJson(BASE + "/usage/measure", "", 200).get("data");
        assertThat(result.has("complete")).isTrue();
        assertThat(result.get("failed").isArray()).isTrue();
        LocalDate.parse(getData(BASE + "/schools").get("month").asText() + "-01");
    }
}
