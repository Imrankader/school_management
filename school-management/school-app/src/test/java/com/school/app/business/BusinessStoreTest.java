package com.school.app.business;

import com.school.app.business.model.*;
import com.school.app.business.store.BusinessStore;
import com.school.app.business.store.UsageStore;
import com.school.app.business.store.UsageStore.ActiveUser;
import com.school.app.business.store.UsageStore.UsageCount;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class BusinessStoreTest {

    @Autowired BusinessStore store;
    @Autowired UsageStore usage;
    @Autowired @Qualifier("authDataSource") DataSource auth;

    private static final YearMonth DEC = YearMonth.of(2026, 12);
    private static final LocalDate DAY = LocalDate.of(2026, 12, 19);

    @BeforeEach @AfterEach
    void reset() {
        BusinessTestSupport.reset(auth);
    }

    private static BigDecimal bd(String v) { return new BigDecimal(v); }

    @Test
    void seedsFourPlansOnce() {
        BusinessTestSupport.runSchema(auth);
        BusinessTestSupport.runSchema(auth);
        List<Plan> plans = store.plans();
        assertThat(plans).extracting(Plan::name).containsExactly("Small", "Medium", "Large", "Very Large");
        assertThat(plans.get(3).annualPrice()).isEqualByComparingTo("58000");
        assertThat(plans.get(3).extraPerStudent()).isEqualByComparingTo("40");
        assertThat(plans.get(3).maxStudents()).isNull();
        assertThat(plans.get(0).minStudents()).isZero();
        assertThat(plans.get(0).maxStudents()).isEqualTo(300);
        assertThat(plans.get(1).setupFee()).isEqualByComparingTo("5000");
    }

    @Test
    void aSecondStartKeepsTheOwnersChanges() {
        Plan small = store.plans().get(0);
        store.replacePlans(List.of(new Plan(null, "Small", 0, null, bd("20000"), bd("0"), bd("3000"))));
        Settings s = store.settings();
        store.saveSettings(new Settings(bd("95"), s.targetMarginPercent(), s.oracleFreeOcpuHours(),
                s.oracleFreeGbHours(), s.oracleFreeDiskGb(), s.schoolsPerServer(), s.supportCostPerSchoolMonth()));
        BusinessTestSupport.runSchema(auth);
        assertThat(store.plans()).hasSize(1);
        assertThat(store.plans().get(0).annualPrice()).isEqualByComparingTo("20000");
        assertThat(store.settings().usdInrRate()).isEqualByComparingTo("95");
        assertThat(small.name()).isEqualTo("Small");
    }

    @Test
    void seedSettingsAndPrices() {
        Settings s = store.settings();
        assertThat(s.usdInrRate()).isEqualByComparingTo("93");
        assertThat(s.targetMarginPercent()).isEqualByComparingTo("40");
        assertThat(s.oracleFreeOcpuHours()).isEqualByComparingTo("1500");
        assertThat(s.oracleFreeGbHours()).isEqualByComparingTo("9000");
        assertThat(s.oracleFreeDiskGb()).isEqualByComparingTo("200");
        assertThat(s.schoolsPerServer()).isEqualTo(50);
        assertThat(s.supportCostPerSchoolMonth()).isEqualByComparingTo("0");
        OraclePrices p = store.oraclePrices();
        assertThat(p.ocpuHour()).isEqualByComparingTo("0.9298");
        assertThat(p.gbHour()).isEqualByComparingTo("0.13947");
        assertThat(p.diskGbMonth()).isEqualByComparingTo("2.37099");
        assertThat(p.perfUnitMonth()).isEqualByComparingTo("0.158066");
        assertThat(p.fetchedAt().toLocalDate()).isEqualTo(LocalDate.of(2026, 12, 19));
    }

    @Test
    void contractIsInsertedThenUpdated() {
        store.saveContract(new Contract(7, "School A", bd("18000"), bd("3000"), DAY, null, "first"), "owner@x");
        store.saveContract(new Contract(7, "School A", bd("20000"), bd("3000"), DAY, LocalDate.of(2027, 12, 18), "second"), "owner@x");
        assertThat(store.contracts()).hasSize(1);
        Contract c = store.contracts().get(0);
        assertThat(c.agreedAnnualPrice()).isEqualByComparingTo("20000");
        assertThat(c.endDate()).isEqualTo(LocalDate.of(2027, 12, 18));
        assertThat(c.note()).isEqualTo("second");
    }

    @Test
    void voidedPaymentStaysInTheListWithItsReason() {
        Payment saved = store.addPayment(new Payment(null, 7, "School A", bd("5000"), PaymentType.SUBSCRIPTION, DAY,
                "UPI", "part", "owner@x", null, null, null));
        assertThat(saved.id()).isNotNull();
        assertThat(saved.createdAt()).isNotNull();
        assertThat(store.voidPayment(saved.id(), "typed twice")).isTrue();
        assertThat(store.voidPayment(saved.id(), "again")).isFalse();
        assertThat(store.voidPayment(999_999L, "none")).isFalse();
        List<Payment> all = store.payments();
        assertThat(all).hasSize(1);
        assertThat(all.get(0).voidReason()).isEqualTo("typed twice");
        assertThat(all.get(0).voidedAt()).isNotNull();
        assertThat(all.get(0).type()).isEqualTo(PaymentType.SUBSCRIPTION);
    }

    @Test
    void oracleCostRoundTrip() {
        Cost oracle = store.saveCost(new Cost(null, "Oracle VM", CostCategory.SERVER, "Oracle", CalcMode.ORACLE, bd("0"),
                Currency.INR, BillingCycle.MONTHLY, DAY, null, false, new OracleSize(bd("2"), bd("12"), bd("50"), 10, true), null));
        Cost manual = store.saveCost(new Cost(null, "Domain", CostCategory.DOMAIN, "Reg", CalcMode.MANUAL, bd("999"),
                Currency.USD, BillingCycle.YEARLY, DAY, null, true, null, "renews"));
        assertThat(oracle.id()).isNotNull();
        List<Cost> all = store.costs();
        assertThat(all).hasSize(2);
        Cost o = all.stream().filter(c -> c.id().equals(oracle.id())).findFirst().orElseThrow();
        assertThat(o.oracle().ocpus()).isEqualByComparingTo("2");
        assertThat(o.oracle().vpu()).isEqualTo(10);
        assertThat(o.oracle().freeAllowance()).isTrue();
        Cost m = all.stream().filter(c -> c.id().equals(manual.id())).findFirst().orElseThrow();
        assertThat(m.oracle()).isNull();
        assertThat(m.currency()).isEqualTo(Currency.USD);
        assertThat(m.coveredByCredits()).isTrue();
        store.saveCost(new Cost(m.id(), "Domain", CostCategory.DOMAIN, "Reg", CalcMode.MANUAL, bd("1200"),
                Currency.USD, BillingCycle.YEARLY, DAY, LocalDate.of(2027, 1, 1), true, null, "renews"));
        assertThat(store.costs()).hasSize(2);
        assertThat(store.costs().stream().filter(c -> c.id().equals(m.id())).findFirst().orElseThrow().amount())
                .isEqualByComparingTo("1200");
    }

    @Test
    void billReplacesTheSameMonth() {
        Cost c = store.saveCost(new Cost(null, "Server", CostCategory.SERVER, "AWS", CalcMode.MANUAL, bd("100"),
                Currency.USD, BillingCycle.MONTHLY, DAY, null, false, null, null));
        store.saveBill(new Bill(c.id(), DEC, bd("20"), Currency.USD, "first"));
        store.saveBill(new Bill(c.id(), DEC, bd("25"), Currency.USD, "second"));
        assertThat(store.bills()).hasSize(1);
        assertThat(store.bills().get(0).amount()).isEqualByComparingTo("25");
        assertThat(store.bills().get(0).month()).isEqualTo(DEC);
        store.deleteBill(c.id(), DEC);
        assertThat(store.bills()).isEmpty();
    }

    @Test
    void usageAddsUp() {
        usage.add(List.of(new UsageCount(1, DAY, 3, 1)), List.of(new ActiveUser(DEC, 1, 7)));
        usage.add(List.of(new UsageCount(1, DAY, 4, 0)), List.of(new ActiveUser(DEC, 1, 7)));
        assertThat(usage.usage(DEC).get(1L)[0]).isEqualTo(7);
        assertThat(usage.usage(DEC).get(1L)[1]).isEqualTo(1);
        assertThat(usage.activeUsers(DEC).get(1L)).isEqualTo(1);
        assertThat(usage.usage(YearMonth.of(2026, 11))).isEmpty();
        assertThat(usage.countingSince()).contains(DAY);
    }

    @Test
    void nothingIsSavedWhenOneRowFails() {
        assertThatThrownBy(() -> usage.add(
                List.of(new UsageCount(1, DAY, 5, 0), new UsageCount(1, DAY, -10, 0)),
                List.of(new ActiveUser(DEC, 1, 7))))
                .isInstanceOf(RuntimeException.class);
        assertThat(usage.usage(DEC)).isEmpty();
        assertThat(usage.activeUsers(DEC)).isEmpty();
        assertThat(usage.countingSince()).isEmpty();
    }

    @Test
    void storageUsesTheLatestSnapshotUpToTheMonthEnd() {
        usage.saveStorage(LocalDate.of(2026, 12, 5), Map.of(1L, 100L, 2L, 50L), 1000L);
        usage.saveStorage(LocalDate.of(2026, 12, 20), Map.of(1L, 200L), 2000L);
        assertThat(usage.storage(DEC)).containsOnly(Map.entry(1L, 200L));
        assertThat(usage.storage(YearMonth.of(2026, 11))).containsOnly(Map.entry(1L, 100L), Map.entry(2L, 50L));
        assertThat(usage.totalDatabaseBytes()).isEqualTo(2000L);
        assertThat(usage.storageMeasuredOn(LocalDate.of(2026, 12, 20))).isTrue();
        assertThat(usage.storageMeasuredOn(LocalDate.of(2026, 12, 21))).isFalse();
        usage.saveStorage(LocalDate.of(2026, 12, 20), Map.of(3L, 9L), 3000L);
        assertThat(usage.storage(DEC)).containsOnly(Map.entry(3L, 9L));
        assertThat(usage.totalDatabaseBytes()).isEqualTo(3000L);
    }
}
