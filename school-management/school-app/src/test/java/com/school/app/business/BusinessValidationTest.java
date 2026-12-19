package com.school.app.business;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Wrong input gets a 400 with a sentence the page can show as it is; an unknown id gets a 404. */
class BusinessValidationTest extends BusinessApiTestBase {

    private static final String BASE = "/api/business";

    private void sentence(JsonNode answer, String... words) {
        String message = answer.get("message").asText();
        assertThat(message).isNotBlank().endsWith(".");
        for (String w : words) assertThat(message.toLowerCase()).contains(w.toLowerCase());
    }

    @Test
    void paymentAmountsMustBeAboveZeroAndSmallEnough() throws Exception {
        sentence(addPayment(schoolA, "0", "SUBSCRIPTION", "2026-12-01", 400), "amount");
        sentence(addPayment(schoolA, "-5", "SUBSCRIPTION", "2026-12-01", 400), "amount");
        sentence(addPayment(schoolA, "100000000", "SUBSCRIPTION", "2026-12-01", 400), "amount");
        sentence(addPayment(schoolA, "100", "WRONG", "2026-12-01", 400), "type");
    }

    @Test
    void unknownSchoolIsNotFound() throws Exception {
        long nobody = 987654321L;
        postJson(BASE + "/payments", "{\"schoolId\":" + nobody + ",\"amount\":100,\"type\":\"SUBSCRIPTION\",\"paidOn\":\"2026-12-01\"}", 404);
        putJson(BASE + "/schools/" + nobody + "/contract",
                "{\"agreedAnnualPrice\":18000,\"setupFee\":0,\"startDate\":\"2026-12-01\"}", 404);
    }

    @Test
    void anEndBeforeTheStartIsRefused() throws Exception {
        sentence(putJson(BASE + "/schools/" + schoolA.getId() + "/contract",
                "{\"agreedAnnualPrice\":18000,\"setupFee\":0,\"startDate\":\"2026-12-10\",\"endDate\":\"2026-12-09\"}", 400), "end");
        sentence(addCost("Server", "SERVER", "MONTHLY", "100", "2026-12-10", "2026-12-09", 400), "end");
        sentence(putJson(BASE + "/schools/" + schoolA.getId() + "/contract",
                "{\"agreedAnnualPrice\":-1,\"setupFee\":0,\"startDate\":\"2026-12-10\"}", 400), "price");
    }

    @Test
    void planListsMustStartAtZeroAndHaveNoGapOrOverlap() throws Exception {
        String ok = "[{\"name\":\"S\",\"minStudents\":0,\"maxStudents\":300,\"annualPrice\":18000,\"extraPerStudent\":0,\"setupFee\":3000},"
                + "{\"name\":\"M\",\"minStudents\":301,\"maxStudents\":null,\"annualPrice\":32000,\"extraPerStudent\":0,\"setupFee\":5000}]";
        putJson(BASE + "/plans", ok, 200);
        String gap = ok.replace("\"minStudents\":301", "\"minStudents\":350");
        String overlap = ok.replace("\"minStudents\":301", "\"minStudents\":250");
        String notZero = ok.replace("\"minStudents\":0", "\"minStudents\":5");
        String twoOpen = ok.replace("\"maxStudents\":300", "\"maxStudents\":null");
        sentence(putJson(BASE + "/plans", gap, 400), "plan");
        sentence(putJson(BASE + "/plans", overlap, 400), "plan");
        sentence(putJson(BASE + "/plans", notZero, 400), "0");
        sentence(putJson(BASE + "/plans", twoOpen, 400), "plan");
        sentence(putJson(BASE + "/plans", "[]", 400), "plan");
        // the failed saves left the good list in place
        assertThat(getData(BASE + "/plans")).hasSize(2);
    }

    @Test
    void aVoidNeedsAReasonAndWorksOnce() throws Exception {
        long id = addPayment(schoolA, "100", "SUBSCRIPTION", "2026-12-01", 200).get("data").get("id").asLong();
        sentence(postJson(BASE + "/payments/" + id + "/void", "{\"reason\":\"\"}", 400), "reason");
        sentence(postJson(BASE + "/payments/" + id + "/void", "{}", 400), "reason");
        postJson(BASE + "/payments/" + id + "/void", "{\"reason\":\"entered twice\"}", 200);
        sentence(postJson(BASE + "/payments/" + id + "/void", "{\"reason\":\"again\"}", 400), "already");
        postJson(BASE + "/payments/987654321/void", "{\"reason\":\"x\"}", 404);
    }

    @Test
    void onlyOneOracleCostMayUseTheFreeAllowanceAtATime() throws Exception {
        String oracle = "{\"name\":\"Oracle\",\"category\":\"SERVER\",\"provider\":\"Oracle\",\"calcMode\":\"ORACLE\",\"amount\":0,"
                + "\"currency\":\"INR\",\"billingCycle\":\"MONTHLY\",\"startDate\":\"2026-12-01\",\"coveredByCredits\":false,"
                + "\"oracle\":{\"ocpus\":2,\"memoryGb\":12,\"diskGb\":50,\"vpu\":10,\"freeAllowance\":true}}";
        postJson(BASE + "/costs", oracle, 200);
        sentence(postJson(BASE + "/costs", oracle, 400), "allowance");
        // without the allowance a second one is fine
        postJson(BASE + "/costs", oracle.replace("\"freeAllowance\":true", "\"freeAllowance\":false"), 200);
        // an Oracle cost without a size is refused
        sentence(postJson(BASE + "/costs", oracle.replaceAll(",\"oracle\":\\{.*}}", "}"), 400), "size");
    }

    @Test
    void badMonthsAreRefused() throws Exception {
        sentence(getAs(BASE + "/overview?month=2026-13", 400), "month");
        sentence(getAs(BASE + "/schools?month=abc", 400), "month");
        sentence(getAs(BASE + "/costs?month=2026-13", 400), "month");
        putJson(BASE + "/costs/1/bills/2026-13", "{\"amount\":1,\"currency\":\"INR\"}", 400);
    }

    @Test
    void projectionNumbersAreChecked() throws Exception {
        sentence(getAs(BASE + "/projection?schools=0", 400), "schools");
        sentence(getAs(BASE + "/projection?schools=abc", 400), "schools");
        sentence(getAs(BASE + "/projection?schools=1,2,3,4,5,6,7,8,9,10,11", 400), "schools");
        sentence(getAs(BASE + "/projection?schools=10001", 400), "schools");
    }

    @Test
    void settingsAreChecked() throws Exception {
        String good = "{\"usdInrRate\":93,\"targetMarginPercent\":40,\"oracleFreeOcpuHours\":1500,\"oracleFreeGbHours\":9000,"
                + "\"oracleFreeDiskGb\":200,\"schoolsPerServer\":50,\"supportCostPerSchoolMonth\":0}";
        putJson(BASE + "/settings", good, 200);
        sentence(putJson(BASE + "/settings", good.replace("\"usdInrRate\":93", "\"usdInrRate\":0"), 400), "rate");
        sentence(putJson(BASE + "/settings", good.replace("\"targetMarginPercent\":40", "\"targetMarginPercent\":100"), 400), "margin");
        sentence(putJson(BASE + "/settings", good.replace("\"schoolsPerServer\":50", "\"schoolsPerServer\":0"), 400), "server");
    }

    @Test
    void unreadableJsonIsABadRequest() throws Exception {
        postJson(BASE + "/payments", "{not json", 400);
        postJson(BASE + "/costs", "{\"name\":\"x\",\"category\":\"NOPE\"}", 400);
    }

    @Test
    void aBillForAnUnknownCostIsNotFound() throws Exception {
        putJson(BASE + "/costs/987654321/bills/2026-12", "{\"amount\":1,\"currency\":\"INR\"}", 404);
    }
}
