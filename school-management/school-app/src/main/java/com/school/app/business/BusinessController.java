package com.school.app.business;

import com.school.app.business.BusinessRequests.BillRequest;
import com.school.app.business.BusinessRequests.ContractRequest;
import com.school.app.business.BusinessRequests.CostRequest;
import com.school.app.business.BusinessRequests.MoveToOracleRequest;
import com.school.app.business.BusinessRequests.PaymentRequest;
import com.school.app.business.BusinessRequests.PlanRequest;
import com.school.app.business.BusinessRequests.VoidRequest;
import com.school.app.business.BusinessViews.Costs;
import com.school.app.business.BusinessViews.Measured;
import com.school.app.business.BusinessViews.Me;
import com.school.app.business.BusinessViews.Overview;
import com.school.app.business.BusinessViews.PriceRefresh;
import com.school.app.business.BusinessViews.ProjectionAnswer;
import com.school.app.business.BusinessViews.Schools;
import com.school.app.business.model.Contract;
import com.school.app.business.model.Cost;
import com.school.app.business.model.OraclePrices;
import com.school.app.business.model.Payment;
import com.school.app.business.model.Plan;
import com.school.app.business.model.Settings;
import com.school.auth.entity.User;
import com.school.common.dto.ApiResponse;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The owner API. Every method asks the access guard first, which re-reads the account, so nothing here runs for a
 * suspended or wrong-role user. The perimeter also keeps /api/business to the BUSINESS_OWNER role.
 */
@RestController
@RequestMapping("/api/business")
public class BusinessController {

    private final BusinessAccessGuard guard;
    private final BusinessService service;

    public BusinessController(BusinessAccessGuard guard, BusinessService service) {
        this.guard = guard;
        this.service = service;
    }

    @GetMapping("/me")
    public ApiResponse<Me> me() {
        User owner = guard.requireOwner();
        return ApiResponse.success(new Me(owner.getName(), owner.getEmail()));
    }

    @GetMapping("/overview")
    public ApiResponse<Overview> overview(@RequestParam(name = "month", required = false) String month) {
        guard.requireOwner();
        return ApiResponse.success(service.overview(service.parseMonth(month)));
    }

    @GetMapping("/schools")
    public ApiResponse<Schools> schools(@RequestParam(name = "month", required = false) String month) {
        guard.requireOwner();
        return ApiResponse.success(service.schools(service.parseMonth(month)));
    }

    @PutMapping("/schools/{id}/contract")
    public ApiResponse<Contract> saveContract(@PathVariable("id") long id, @RequestBody ContractRequest request) {
        guard.requireOwner();
        return ApiResponse.success(service.saveContract(id, request));
    }

    @GetMapping("/payments")
    public ApiResponse<List<Payment>> payments() {
        guard.requireOwner();
        return ApiResponse.success(service.payments());
    }

    @PostMapping("/payments")
    public ApiResponse<Payment> addPayment(@RequestBody PaymentRequest request) {
        guard.requireOwner();
        return ApiResponse.success(service.addPayment(request));
    }

    @PostMapping("/payments/{id}/void")
    public ApiResponse<Payment> voidPayment(@PathVariable("id") long id, @RequestBody VoidRequest request) {
        guard.requireOwner();
        return ApiResponse.success(service.voidPayment(id, request == null ? null : request.reason()));
    }

    @GetMapping("/plans")
    public ApiResponse<List<Plan>> plans() {
        guard.requireOwner();
        return ApiResponse.success(service.plans());
    }

    @PutMapping("/plans")
    public ApiResponse<List<Plan>> savePlans(@RequestBody List<PlanRequest> request) {
        guard.requireOwner();
        return ApiResponse.success(service.savePlans(request));
    }

    @GetMapping("/costs")
    public ApiResponse<Costs> costs(@RequestParam(name = "month", required = false) String month) {
        guard.requireOwner();
        return ApiResponse.success(service.costs(service.parseMonth(month)));
    }

    @PostMapping("/costs")
    public ApiResponse<Cost> addCost(@RequestBody CostRequest request) {
        guard.requireOwner();
        return ApiResponse.success(service.saveCost(null, request));
    }

    @PutMapping("/costs/{id}")
    public ApiResponse<Cost> updateCost(@PathVariable("id") long id, @RequestBody CostRequest request) {
        guard.requireOwner();
        return ApiResponse.success(service.saveCost(id, request));
    }

    @PutMapping("/costs/{id}/bills/{month}")
    public ApiResponse<String> saveBill(@PathVariable("id") long id, @PathVariable("month") String month, @RequestBody BillRequest request) {
        guard.requireOwner();
        service.saveBill(id, month, request);
        return ApiResponse.success("The real bill was saved.", null);
    }

    @DeleteMapping("/costs/{id}/bills/{month}")
    public ApiResponse<String> deleteBill(@PathVariable("id") long id, @PathVariable("month") String month) {
        guard.requireOwner();
        service.deleteBill(id, month);
        return ApiResponse.success("The real bill was removed.", null);
    }

    @PostMapping("/costs/move-to-oracle")
    public ApiResponse<List<Cost>> moveToOracle(@RequestBody MoveToOracleRequest request) {
        guard.requireOwner();
        return ApiResponse.success(service.moveToOracle(request));
    }

    @GetMapping("/oracle-prices")
    public ApiResponse<OraclePrices> oraclePrices() {
        guard.requireOwner();
        return ApiResponse.success(service.oraclePrices());
    }

    @PostMapping("/oracle-prices/refresh")
    public ApiResponse<PriceRefresh> refreshOraclePrices() {
        guard.requireOwner();
        return ApiResponse.success(service.refreshOraclePrices());
    }

    @GetMapping("/settings")
    public ApiResponse<Settings> settings() {
        guard.requireOwner();
        return ApiResponse.success(service.settings());
    }

    @PutMapping("/settings")
    public ApiResponse<Settings> saveSettings(@RequestBody Settings request) {
        guard.requireOwner();
        return ApiResponse.success(service.saveSettings(request));
    }

    @GetMapping("/projection")
    public ApiResponse<ProjectionAnswer> projection(@RequestParam(name = "schools", required = false) String schools) {
        guard.requireOwner();
        return ApiResponse.success(service.projection(schools));
    }

    @PostMapping("/usage/measure")
    public ApiResponse<Measured> measure() {
        guard.requireOwner();
        return ApiResponse.success(service.measureNow());
    }
}
