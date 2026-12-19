package com.school.app.business;

import com.school.app.business.BusinessRequests.BillRequest;
import com.school.app.business.BusinessRequests.ContractRequest;
import com.school.app.business.BusinessRequests.CostRequest;
import com.school.app.business.BusinessRequests.MoveToOracleRequest;
import com.school.app.business.BusinessRequests.OracleSizeRequest;
import com.school.app.business.BusinessRequests.PaymentRequest;
import com.school.app.business.BusinessRequests.PlanRequest;
import com.school.app.business.BusinessViews.BillRow;
import com.school.app.business.BusinessViews.CategoryAmount;
import com.school.app.business.BusinessViews.CostRow;
import com.school.app.business.BusinessViews.Costs;
import com.school.app.business.BusinessViews.DeletedContract;
import com.school.app.business.BusinessViews.DeletedSchools;
import com.school.app.business.BusinessViews.Measured;
import com.school.app.business.BusinessViews.Overview;
import com.school.app.business.BusinessViews.PriceRefresh;
import com.school.app.business.BusinessViews.ProjectionAnswer;
import com.school.app.business.BusinessViews.SchoolRow;
import com.school.app.business.BusinessViews.Schools;
import com.school.app.business.BusinessViews.TrendPoint;
import com.school.app.business.BusinessViews.Year;
import com.school.app.business.SchoolFactsReader.Facts;
import com.school.app.business.calc.Advice;
import com.school.app.business.calc.AdviceInput;
import com.school.app.business.calc.CostCalculator;
import com.school.app.business.calc.CostLine;
import com.school.app.business.calc.CostSharer;
import com.school.app.business.calc.PlanPricing;
import com.school.app.business.calc.PriceSuggester;
import com.school.app.business.calc.ProfitAdvisor;
import com.school.app.business.calc.Projection;
import com.school.app.business.calc.ProjectionCalculator;
import com.school.app.business.calc.RevenueCalculator;
import com.school.app.business.calc.SchoolResult;
import com.school.app.business.calc.Suggestion;
import com.school.app.business.model.Bill;
import com.school.app.business.model.BillingCycle;
import com.school.app.business.model.CalcMode;
import com.school.app.business.model.Contract;
import com.school.app.business.model.Cost;
import com.school.app.business.model.CostCategory;
import com.school.app.business.model.Currency;
import com.school.app.business.model.OraclePrices;
import com.school.app.business.model.OracleSize;
import com.school.app.business.model.Payment;
import com.school.app.business.model.PaymentType;
import com.school.app.business.model.Plan;
import com.school.app.business.model.SchoolFacts;
import com.school.app.business.model.Settings;
import com.school.app.business.oracle.OraclePriceClient;
import com.school.app.business.oracle.OraclePriceException;
import com.school.app.business.store.BusinessStore;
import com.school.app.business.store.UsageStore;
import com.school.app.business.usage.StorageMeter;
import com.school.app.business.usage.StorageMeter.StorageResult;
import com.school.auth.entity.AuditLogEntry;
import com.school.auth.entity.School;
import com.school.auth.repository.AuditLogRepository;
import com.school.auth.repository.SchoolRepository;
import com.school.common.enums.Role;
import com.school.common.exception.BadRequestException;
import com.school.common.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Puts the stores and the money rules together for the owner API, checks every input with a sentence the page can
 * show as it is, and writes each change to the audit log (without a school, so school admins never see it).
 * Every figure is calculated here from what the stores hold: nothing money-related is saved except what the owner typed.
 */
@Service
public class BusinessService {

    private static final BigDecimal MAX_MONEY = new BigDecimal("99999999.99");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final BusinessStore store;
    private final UsageStore usage;
    private final SchoolFactsReader reader;
    private final StorageMeter meter;
    private final OraclePriceClient oracle;
    private final SchoolRepository schoolRepository;
    private final AuditLogRepository auditLogRepository;
    private final Clock clock;

    public BusinessService(BusinessStore store, UsageStore usage, SchoolFactsReader reader, StorageMeter meter,
                           OraclePriceClient oracle, SchoolRepository schoolRepository, AuditLogRepository auditLogRepository,
                           @Qualifier("businessClock") Clock clock) {
        this.store = store;
        this.usage = usage;
        this.reader = reader;
        this.meter = meter;
        this.oracle = oracle;
        this.schoolRepository = schoolRepository;
        this.auditLogRepository = auditLogRepository;
        this.clock = clock;
    }

    // ================================================================== reading: everything is read once, then calculated

    /** Everything the money rules need, read once per request. */
    private record Books(List<Plan> plans, List<Contract> contracts, List<Payment> payments, List<Cost> costs,
                         List<Bill> bills, OraclePrices prices, Settings settings) { }

    /** The figures of one month. */
    private record Month(YearMonth month, List<CostLine> lines, BigDecimal totalCost, BigDecimal earned, BigDecimal received,
                         BigDecimal profit, BigDecimal averagePrice) { }

    private Books books() {
        return new Books(store.plans(), store.contracts(), store.payments(), store.costs(), store.bills(),
                store.oraclePrices(), store.settings());
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    public YearMonth parseMonth(String text) {
        if (text == null || text.isBlank()) return YearMonth.now(clock);
        try {
            YearMonth m = YearMonth.parse(text.trim());
            if (m.getYear() < 2000 || m.getYear() > 2100) throw new DateTimeException("out of range");
            return m;
        } catch (DateTimeException e) {
            throw new BadRequestException("The month must look like 2026-12.");
        }
    }

    private static BigDecimal sum(Iterable<BigDecimal> values) {
        BigDecimal total = BigDecimal.ZERO;
        for (BigDecimal v : values) total = total.add(v);
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal earnedIn(Books b, YearMonth month) {
        BigDecimal total = RevenueCalculator.otherIncome(b.payments(), month);
        for (Contract c : b.contracts()) total = total.add(RevenueCalculator.earned(c, month));
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private List<CostLine> linesIn(Books b, YearMonth month) {
        return CostCalculator.lines(b.costs(), b.bills(), month, b.prices(), b.settings());
    }

    private static BigDecimal costOf(List<CostLine> lines) {
        return sum(lines.stream().map(CostLine::amount).toList());
    }

    private static boolean covers(Contract c, YearMonth month) {
        return !c.startDate().isAfter(month.atEndOfMonth()) && (c.endDate() == null || !c.endDate().isBefore(month.atDay(1)));
    }

    /** Contracts that run today: these decide the average price. */
    private List<Contract> current(Books b) {
        LocalDate today = today();
        return b.contracts().stream()
                .filter(c -> !c.startDate().isAfter(today) && (c.endDate() == null || !c.endDate().isBefore(today))).toList();
    }

    private Month month(Books b, YearMonth month) {
        List<CostLine> lines = linesIn(b, month);
        BigDecimal cost = costOf(lines);
        BigDecimal earned = earnedIn(b, month);
        return new Month(month, lines, cost, earned, RevenueCalculator.received(b.payments(), month), earned.subtract(cost),
                ProjectionCalculator.averagePrice(current(b), b.plans()));
    }

    private List<SchoolResult> results(Books b, Facts facts, Month m) {
        List<SchoolFacts> active = facts.schools().stream().filter(SchoolFacts::active).toList();
        Map<Long, BigDecimal> shares = CostSharer.share(m.lines(), active);
        Map<Long, Contract> bySchool = new HashMap<>();
        b.contracts().forEach(c -> bySchool.put(c.schoolId(), c));
        LocalDate today = today();
        List<SchoolResult> out = new ArrayList<>();
        for (SchoolFacts s : facts.schools()) {
            Contract c = bySchool.get(s.id());
            BigDecimal share = shares.getOrDefault(s.id(), BigDecimal.ZERO.setScale(2));
            BigDecimal earned = c == null ? BigDecimal.ZERO.setScale(2) : RevenueCalculator.earned(c, m.month());
            String status = (c == null || !covers(c, m.month())) ? "NO_PRICE" : (earned.compareTo(share) < 0 ? "LOSS" : "PROFIT");
            BigDecimal balance = c == null ? null : RevenueCalculator.balance(c,
                    b.payments().stream().filter(p -> p.schoolId() == s.id()).toList(), today);
            Suggestion suggestion = PriceSuggester.suggest(b.plans(), s.students(), share, b.settings());
            out.add(new SchoolResult(s, c, share, earned.subtract(share), balance, suggestion, status,
                    PlanPricing.priceFor(b.plans(), s.students())));
        }
        return out;
    }

    // ================================================================== overview

    public Overview overview(YearMonth month) {
        meter.measureIfNeeded();
        Books b = books();
        Facts facts = reader.read(month);
        Month m = month(b, month);
        List<SchoolResult> results = results(b, facts, m);

        BigDecimal credits = sum(m.lines().stream().filter(l -> l.cost().coveredByCredits()).map(CostLine::amount).toList());
        BigDecimal margin = m.earned().signum() > 0
                ? m.profit().multiply(HUNDRED).divide(m.earned(), 2, RoundingMode.HALF_UP) : null;

        Map<CostCategory, BigDecimal> byCategory = new EnumMap<>(CostCategory.class);
        for (CostLine l : m.lines()) byCategory.merge(l.cost().category(), l.amount(), BigDecimal::add);
        List<CategoryAmount> categories = byCategory.entrySet().stream()
                .map(e -> new CategoryAmount(e.getKey(), e.getValue().setScale(2, RoundingMode.HALF_UP)))
                .sorted(Comparator.comparing(CategoryAmount::amount).reversed()).toList();

        List<TrendPoint> trend = new ArrayList<>();
        for (int i = 11; i >= 0; i--) {
            YearMonth t = month.minusMonths(i);
            BigDecimal earned = earnedIn(b, t);
            BigDecimal cost = costOf(linesIn(b, t));
            trend.add(new TrendPoint(t.toString(), earned, cost, earned.subtract(cost)));
        }

        List<Advice> advice = ProfitAdvisor.advise(new AdviceInput(month, today(), m.lines(), m.profit(), m.averagePrice(),
                results, facts.deletedSchools(), facts.deletedBytes(), b.prices(), b.settings()));

        long paying = b.contracts().stream().filter(c -> covers(c, month)).count();
        return new Overview(month.toString(), m.earned(), m.received(), m.totalCost(), credits, m.profit(), margin,
                ProjectionCalculator.breakEven(m.lines(), m.averagePrice()), m.averagePrice(),
                (int) facts.schools().stream().filter(SchoolFacts::active).count(), (int) paying, !m.lines().isEmpty(),
                categories, trend, financialYear(b, month), advice);
    }

    /** April to March, from its first month up to and including the month asked for. */
    private Year financialYear(Books b, YearMonth month) {
        int startYear = month.getMonthValue() >= 4 ? month.getYear() : month.getYear() - 1;
        YearMonth first = YearMonth.of(startYear, 4);
        BigDecimal earned = BigDecimal.ZERO;
        BigDecimal received = BigDecimal.ZERO;
        BigDecimal cost = BigDecimal.ZERO;
        for (YearMonth m = first; !m.isAfter(month); m = m.plusMonths(1)) {
            earned = earned.add(earnedIn(b, m));
            received = received.add(RevenueCalculator.received(b.payments(), m));
            cost = cost.add(costOf(linesIn(b, m)));
        }
        String label = startYear + "-" + String.format("%02d", (startYear + 1) % 100);
        return new Year(label, earned.setScale(2, RoundingMode.HALF_UP), received.setScale(2, RoundingMode.HALF_UP),
                cost.setScale(2, RoundingMode.HALF_UP), earned.subtract(cost).setScale(2, RoundingMode.HALF_UP));
    }

    // ================================================================== schools

    public Schools schools(YearMonth month) {
        meter.measureIfNeeded();
        Books b = books();
        Facts facts = reader.read(month);
        Month m = month(b, month);
        List<SchoolResult> results = results(b, facts, m);

        List<SchoolRow> rows = new ArrayList<>();
        for (SchoolResult r : results) {
            SchoolFacts f = r.facts();
            BigDecimal earned = r.contract() == null ? BigDecimal.ZERO.setScale(2) : RevenueCalculator.earned(r.contract(), month);
            rows.add(new SchoolRow(f.id(), f.name(), f.active(), f.planType(), f.subscriptionEnd(), f.students(), f.activeUsers(),
                    f.requests(), f.logins(), f.dataBytes(), r.contract(), r.planPrice(), r.suggestion().price(),
                    r.suggestion().fromCosts(), r.monthlyShare(), earned, r.monthlyProfit(), r.balance(), r.status()));
        }

        Set<Long> existing = new HashSet<>();
        facts.schools().forEach(s -> existing.add(s.id()));
        List<DeletedContract> deleted = new ArrayList<>();
        for (Contract c : b.contracts()) {
            if (existing.contains(c.schoolId())) continue;
            deleted.add(new DeletedContract(c, RevenueCalculator.earned(c, month), RevenueCalculator.balance(c,
                    b.payments().stream().filter(p -> p.schoolId() == c.schoolId()).toList(), today())));
        }
        return new Schools(month.toString(), usage.countingSince().map(LocalDate::toString).orElse(null),
                usage.totalDatabaseBytes(), meter.lastComplete(), new DeletedSchools(facts.deletedSchools(), facts.deletedBytes()),
                rows, deleted);
    }

    public Contract saveContract(long schoolId, ContractRequest req) {
        if (req == null) throw new BadRequestException("Enter the agreed price and the start date.");
        BigDecimal price = money(req.agreedAnnualPrice(), "agreed price", true);
        BigDecimal setup = req.setupFee() == null ? BigDecimal.ZERO.setScale(2) : money(req.setupFee(), "setup fee", true);
        if (req.startDate() == null) throw new BadRequestException("Enter the date the contract starts.");
        checkEnd(req.startDate(), req.endDate());
        String name = schoolName(schoolId);
        Contract saved = new Contract(schoolId, name, price, setup, req.startDate(), req.endDate(), text(req.note(), 500, "note"));
        store.saveContract(saved, actor());
        audit("CONTRACT_SAVED", name + ": " + rupees(price) + " a year from " + req.startDate()
                + (req.endDate() == null ? "" : " to " + req.endDate()) + ".");
        return saved;
    }

    /** The school's name from its row, or from its contract when the school has been deleted since. */
    private String schoolName(long schoolId) {
        Optional<School> school = schoolRepository.findById(schoolId);
        if (school.isPresent()) return school.get().getName();
        return store.contracts().stream().filter(c -> c.schoolId() == schoolId).map(Contract::schoolName).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("That school was not found."));
    }

    // ================================================================== payments

    public List<Payment> payments() {
        return store.payments();
    }

    public Payment addPayment(PaymentRequest req) {
        if (req == null || req.schoolId() == null) throw new BadRequestException("Choose the school that paid.");
        BigDecimal amount = money(req.amount(), "payment amount", false);
        PaymentType type = paymentType(req.type());
        if (req.paidOn() == null) throw new BadRequestException("Enter the date the payment was received.");
        String name = schoolName(req.schoolId());
        Payment saved = store.addPayment(new Payment(null, req.schoolId(), name, amount, type, req.paidOn(),
                text(req.method(), 50, "method"), text(req.note(), 500, "note"), actor(), null, null, null));
        audit("PAYMENT_ADDED", name + ": " + rupees(amount) + " " + type.name().toLowerCase(Locale.ENGLISH) + " on " + req.paidOn() + ".");
        return saved;
    }

    private static PaymentType paymentType(String text) {
        try {
            if (text != null) return PaymentType.valueOf(text.trim().toUpperCase(Locale.ENGLISH));
        } catch (IllegalArgumentException ignored) {
            // falls through to the sentence below
        }
        throw new BadRequestException("Choose a payment type (SUBSCRIPTION, SETUP, TRAINING, MIGRATION or OTHER).");
    }

    public Payment voidPayment(long id, String reason) {
        if (reason == null || reason.isBlank()) throw new BadRequestException("Write the reason for voiding this payment.");
        String why = text(reason, 500, "reason");
        Payment existing = store.payments().stream().filter(p -> p.id() == id).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("That payment was not found."));
        if (existing.voidedAt() != null || !store.voidPayment(id, why)) {
            throw new BadRequestException("This payment was already voided.");
        }
        audit("PAYMENT_VOIDED", existing.schoolName() + ": " + rupees(existing.amount()) + " voided. Reason: " + why);
        return store.payments().stream().filter(p -> p.id() == id).findFirst().orElse(existing);
    }

    // ================================================================== plans

    public List<Plan> plans() {
        return store.plans();
    }

    public List<Plan> savePlans(List<PlanRequest> requested) {
        if (requested == null || requested.isEmpty()) throw new BadRequestException("Add at least one plan.");
        List<Plan> plans = new ArrayList<>();
        for (PlanRequest r : requested) {
            if (r == null || r.name() == null || r.name().isBlank()) throw new BadRequestException("Every plan needs a name.");
            if (r.minStudents() == null || r.minStudents() < 0) {
                throw new BadRequestException("Plan " + r.name().trim() + " needs a first student number of 0 or more.");
            }
            if (r.maxStudents() != null && r.maxStudents() < r.minStudents()) {
                throw new BadRequestException("Plan " + r.name().trim() + " ends before it starts.");
            }
            plans.add(new Plan(null, text(r.name(), 60, "plan name"), r.minStudents(), r.maxStudents(),
                    money(r.annualPrice(), "yearly price of plan " + r.name().trim(), true),
                    r.extraPerStudent() == null ? BigDecimal.ZERO.setScale(2) : money(r.extraPerStudent(), "extra price per student", true),
                    r.setupFee() == null ? BigDecimal.ZERO.setScale(2) : money(r.setupFee(), "setup fee of plan " + r.name().trim(), true)));
        }
        plans.sort(Comparator.comparingInt(Plan::minStudents));
        if (plans.get(0).minStudents() != 0) throw new BadRequestException("The first plan must start at 0 students.");
        for (int i = 0; i < plans.size(); i++) {
            Plan p = plans.get(i);
            boolean last = i == plans.size() - 1;
            if (!last && p.maxStudents() == null) throw new BadRequestException("Only the last plan can have no upper limit.");
            if (!last && p.maxStudents() + 1 != plans.get(i + 1).minStudents()) {
                throw new BadRequestException("Plan " + plans.get(i + 1).name() + " must start at " + (p.maxStudents() + 1)
                        + " students, right after plan " + p.name() + ". There must be no gap or overlap.");
            }
        }
        store.replacePlans(plans);
        audit("PLANS_SAVED", plans.size() + " plans saved.");
        return store.plans();
    }

    // ================================================================== costs

    public Costs costs(YearMonth month) {
        Books b = books();
        List<CostLine> lines = linesIn(b, month);
        Map<Long, CostLine> byId = new HashMap<>();
        lines.forEach(l -> byId.put(l.cost().id(), l));
        List<CostRow> rows = new ArrayList<>();
        for (Cost c : b.costs()) {
            CostLine line = byId.get(c.id());
            rows.add(new CostRow(c.id(), c.name(), c.category(), c.provider(), c.calcMode(), c.amount(), c.currency(),
                    c.billingCycle(), c.startDate(), c.endDate(), c.coveredByCredits(), c.oracle(), c.note(),
                    line == null ? BigDecimal.ZERO.setScale(2) : line.amount(), line != null && line.realBill()));
        }
        List<BillRow> bills = b.bills().stream()
                .map(x -> new BillRow(x.costId(), x.month().toString(), x.amount(), x.currency(), x.note())).toList();
        return new Costs(month.toString(), rows, bills, costOf(lines), b.prices());
    }

    public Cost saveCost(Long id, CostRequest req) {
        List<Cost> all = store.costs();
        if (id != null && all.stream().noneMatch(c -> c.id().equals(id))) {
            throw new ResourceNotFoundException("That cost was not found.");
        }
        if (req == null) throw new BadRequestException("Enter the cost.");
        if (req.name() == null || req.name().isBlank()) throw new BadRequestException("Give the cost a name.");
        if (req.category() == null) throw new BadRequestException("Choose a cost category.");
        if (req.startDate() == null) throw new BadRequestException("Enter the date the cost starts.");
        checkEnd(req.startDate(), req.endDate());
        CalcMode mode = req.calcMode() == null ? CalcMode.MANUAL : req.calcMode();
        BillingCycle cycle = req.billingCycle() == null ? BillingCycle.MONTHLY : req.billingCycle();
        Currency currency = req.currency() == null ? Currency.INR : req.currency();
        OracleSize size = null;
        BigDecimal amount;
        if (mode == CalcMode.ORACLE) {
            size = oracleSize(req.oracle());
            amount = BigDecimal.ZERO.setScale(2);
            currency = Currency.INR;
            cycle = BillingCycle.MONTHLY;
            checkAllowance(all, id, size.freeAllowance(), req.startDate(), req.endDate());
        } else {
            amount = money(req.amount(), "cost amount", true);
        }
        Cost saved = store.saveCost(new Cost(id, text(req.name(), 120, "name"), req.category(), text(req.provider(), 60, "provider"),
                mode, amount, currency, cycle, req.startDate(), req.endDate(), Boolean.TRUE.equals(req.coveredByCredits()), size,
                text(req.note(), 500, "note")));
        audit("COST_SAVED", saved.name() + " (" + saved.category() + ", " + saved.billingCycle() + ") from " + saved.startDate()
                + (saved.endDate() == null ? "" : " to " + saved.endDate()) + ".");
        return saved;
    }

    private static OracleSize oracleSize(OracleSizeRequest r) {
        if (r == null || r.ocpus() == null || r.memoryGb() == null || r.diskGb() == null) {
            throw new BadRequestException("An Oracle cost needs a server size: OCPUs, memory and disk.");
        }
        return oracleSize(r.ocpus(), r.memoryGb(), r.diskGb(), r.vpu(), r.freeAllowance());
    }

    private static OracleSize oracleSize(BigDecimal ocpus, BigDecimal memoryGb, BigDecimal diskGb, Integer vpu, Boolean free) {
        if (ocpus == null || memoryGb == null || diskGb == null) {
            throw new BadRequestException("An Oracle cost needs a server size: OCPUs, memory and disk.");
        }
        if (ocpus.signum() <= 0 || memoryGb.signum() <= 0 || diskGb.signum() <= 0) {
            throw new BadRequestException("The server size must be above zero for OCPUs, memory and disk.");
        }
        if (ocpus.compareTo(BigDecimal.valueOf(1000)) > 0 || memoryGb.compareTo(BigDecimal.valueOf(100000)) > 0
                || diskGb.compareTo(BigDecimal.valueOf(1000000)) > 0) {
            throw new BadRequestException("That server size is too large to be believable.");
        }
        int performance = vpu == null ? 10 : vpu;
        if (performance < 0 || performance > 120) throw new BadRequestException("Disk performance (VPU) must be from 0 to 120.");
        return new OracleSize(ocpus, memoryGb, diskGb, performance, Boolean.TRUE.equals(free));
    }

    /** Only one Oracle cost at a time may use the free allowance (spec R5). */
    private static void checkAllowance(List<Cost> all, Long ownId, boolean wants, LocalDate start, LocalDate end) {
        if (!wants) return;
        for (Cost other : all) {
            if (other.id().equals(ownId) || other.calcMode() != CalcMode.ORACLE || other.oracle() == null
                    || !other.oracle().freeAllowance()) continue;
            if (overlaps(start, end, other.startDate(), other.endDate())) {
                throw new BadRequestException("Only one Oracle cost at a time can use the free allowance. "
                        + other.name() + " already uses it in this period.");
            }
        }
    }

    private static boolean overlaps(LocalDate s1, LocalDate e1, LocalDate s2, LocalDate e2) {
        boolean firstEndsBefore = e1 != null && e1.isBefore(s2);
        boolean secondEndsBefore = e2 != null && e2.isBefore(s1);
        return !firstEndsBefore && !secondEndsBefore;
    }

    public void saveBill(long costId, String monthText, BillRequest req) {
        YearMonth month = parseMonth(monthText);
        Cost cost = findCost(costId);
        if (req == null) throw new BadRequestException("Enter the amount of the bill.");
        BigDecimal amount = money(req.amount(), "bill amount", true);
        Currency currency = req.currency() == null ? Currency.INR : req.currency();
        store.saveBill(new Bill(costId, month, amount, currency, text(req.note(), 500, "note")));
        audit("COST_BILL_SAVED", cost.name() + " " + month + ": real bill " + amount + " " + currency + ".");
    }

    public void deleteBill(long costId, String monthText) {
        YearMonth month = parseMonth(monthText);
        Cost cost = findCost(costId);
        if (!store.deleteBill(costId, month)) throw new ResourceNotFoundException("There is no real bill for that month.");
        audit("COST_BILL_DELETED", cost.name() + " " + month + ": real bill removed.");
    }

    private Cost findCost(long id) {
        return store.costs().stream().filter(c -> c.id() == id).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("That cost was not found."));
    }

    /** In one transaction: the chosen costs end the day before, and an Oracle server cost starts on the date. */
    public List<Cost> moveToOracle(MoveToOracleRequest req) {
        if (req == null || req.date() == null) throw new BadRequestException("Choose the date the move happens.");
        OracleSize size = oracleSize(req.ocpus(), req.memoryGb(), req.diskGb(), req.vpu(), req.freeAllowance());
        List<Cost> all = store.costs();
        Map<Long, Cost> byId = new HashMap<>();
        all.forEach(c -> byId.put(c.id(), c));
        Map<Long, LocalDate> newEnds = new LinkedHashMap<>();
        List<Long> ids = req.endCostIds() == null ? List.of() : req.endCostIds();
        for (Long id : ids) {
            Cost c = id == null ? null : byId.get(id);
            if (c == null) throw new ResourceNotFoundException("One of the costs to end was not found.");
            if (!c.startDate().isBefore(req.date())) {
                throw new BadRequestException(c.name() + " starts on or after the move date, so it cannot end the day before.");
            }
            LocalDate dayBefore = req.date().minusDays(1);
            if (c.endDate() == null || c.endDate().isAfter(dayBefore)) newEnds.put(id, dayBefore);
        }
        List<Cost> remaining = all.stream().map(c -> newEnds.containsKey(c.id()) ? withEnd(c, newEnds.get(c.id())) : c).toList();
        checkAllowance(remaining, null, size.freeAllowance(), req.date(), null);
        Cost created = store.moveToOracle(new Cost(null, "Oracle Cloud server", CostCategory.SERVER, "Oracle", CalcMode.ORACLE,
                BigDecimal.ZERO.setScale(2), Currency.INR, BillingCycle.MONTHLY, req.date(), null, false, size,
                "Moved to Oracle on " + DATE.format(req.date()) + "."), newEnds);
        audit("COSTS_MOVED_TO_ORACLE", "Oracle server " + size.ocpus() + " OCPU / " + size.memoryGb() + " GB / "
                + size.diskGb() + " GB from " + req.date() + "; " + newEnds.size() + " cost(s) ended. Cost id " + created.id() + ".");
        return store.costs();
    }

    private static Cost withEnd(Cost c, LocalDate end) {
        return new Cost(c.id(), c.name(), c.category(), c.provider(), c.calcMode(), c.amount(), c.currency(), c.billingCycle(),
                c.startDate(), end, c.coveredByCredits(), c.oracle(), c.note());
    }

    // ================================================================== Oracle prices, settings, projection, measuring

    public OraclePrices oraclePrices() {
        return store.oraclePrices();
    }

    /** Reads Oracle's list. A failure keeps the prices in use and says so; it is not an error of this request. */
    public PriceRefresh refreshOraclePrices() {
        OraclePrices before = store.oraclePrices();
        try {
            OraclePrices fresh = oracle.fetch();
            store.saveOraclePrices(fresh);
            audit("ORACLE_PRICES_REFRESHED", "Oracle prices updated from the public price list.");
            return new PriceRefresh(true, "The prices were updated from Oracle's price list.", store.oraclePrices());
        } catch (OraclePriceException e) {
            String since = before.fetchedAt() == null ? "" : " The prices from " + DATE.format(before.fetchedAt()) + " are still in use.";
            return new PriceRefresh(false, e.getMessage() + since, before);
        }
    }

    public Settings settings() {
        return store.settings();
    }

    public Settings saveSettings(Settings s) {
        if (s == null || s.usdInrRate() == null || s.targetMarginPercent() == null || s.oracleFreeOcpuHours() == null
                || s.oracleFreeGbHours() == null || s.oracleFreeDiskGb() == null || s.supportCostPerSchoolMonth() == null) {
            throw new BadRequestException("Enter every setting.");
        }
        if (s.usdInrRate().signum() <= 0 || s.usdInrRate().compareTo(BigDecimal.valueOf(10000)) > 0) {
            throw new BadRequestException("The dollar rate must be above zero.");
        }
        if (s.targetMarginPercent().signum() < 0 || s.targetMarginPercent().compareTo(HUNDRED) >= 0) {
            throw new BadRequestException("The target margin must be from 0 up to below 100 percent.");
        }
        if (s.oracleFreeOcpuHours().signum() < 0 || s.oracleFreeGbHours().signum() < 0 || s.oracleFreeDiskGb().signum() < 0) {
            throw new BadRequestException("The free allowance numbers cannot be negative.");
        }
        if (s.schoolsPerServer() < 1 || s.schoolsPerServer() > 100000) {
            throw new BadRequestException("Schools per server must be at least 1.");
        }
        money(s.supportCostPerSchoolMonth(), "support cost per school", true);
        store.saveSettings(s);
        audit("SETTINGS_SAVED", "Dollar rate " + s.usdInrRate() + ", target margin " + s.targetMarginPercent()
                + "%, schools per server " + s.schoolsPerServer() + ".");
        return store.settings();
    }

    public ProjectionAnswer projection(String schoolsText) {
        List<Integer> counts = new ArrayList<>();
        String text = schoolsText == null || schoolsText.isBlank() ? "10,25,50" : schoolsText;
        String sentence = "Enter 1 to 10 numbers of schools, each from 1 to 10,000, for example 10,25,50.";
        String[] parts = text.split(",", -1);
        if (parts.length > 10) throw new BadRequestException(sentence);
        for (String p : parts) {
            try {
                int n = Integer.parseInt(p.trim());
                if (n < 1 || n > 10000) throw new BadRequestException(sentence);
                counts.add(n);
            } catch (NumberFormatException e) {
                throw new BadRequestException(sentence);
            }
        }
        Books b = books();
        Month m = month(b, YearMonth.now(clock));
        List<Projection> rows = counts.stream()
                .map(n -> ProjectionCalculator.project(n, m.averagePrice(), m.lines(), b.prices(), b.settings())).toList();
        return new ProjectionAnswer(m.averagePrice(), b.settings().schoolsPerServer(), rows);
    }

    public Measured measureNow() {
        StorageResult r = meter.measureNow();
        return new Measured(r.complete(), r.failed());
    }

    // ================================================================== checks and audit

    /** An amount from 0 (or above 0) up to 99,999,999.99, rounded to paise. */
    private static BigDecimal money(BigDecimal v, String label, boolean allowZero) {
        if (v == null) throw new BadRequestException("Enter the " + label + ".");
        if (v.signum() < 0) throw new BadRequestException("The " + label + " cannot be negative.");
        if (v.signum() == 0 && !allowZero) throw new BadRequestException("The " + label + " must be above zero.");
        BigDecimal rounded = v.setScale(2, RoundingMode.HALF_UP);
        if (rounded.compareTo(MAX_MONEY) > 0) throw new BadRequestException("The " + label + " must be at most 99,999,999.99.");
        if (rounded.signum() == 0 && !allowZero) throw new BadRequestException("The " + label + " must be above zero.");
        return rounded;
    }

    private static void checkEnd(LocalDate start, LocalDate end) {
        if (end != null && end.isBefore(start)) throw new BadRequestException("The end date cannot be before the start date.");
    }

    private static String text(String value, int max, String label) {
        if (value == null) return null;
        String t = value.trim();
        if (t.length() > max) throw new BadRequestException("The " + label + " can have at most " + max + " characters.");
        return t.isEmpty() ? null : t;
    }

    private static String rupees(BigDecimal amount) {
        return com.school.app.business.calc.Rupees.format(amount);
    }

    private String actor() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a != null && a.getName() != null ? a.getName() : "system";
    }

    /** Written without a school, so school admins (who see their own school's rows) never see these. details stays under 255 characters. */
    private void audit(String action, String details) {
        String d = details == null ? null : (details.length() > 250 ? details.substring(0, 247) + "..." : details);
        auditLogRepository.save(AuditLogEntry.builder().actorEmail(actor()).action(action)
                .targetRole(Role.BUSINESS_OWNER.name()).details(d).createdAt(LocalDateTime.now(clock)).build());
    }
}
