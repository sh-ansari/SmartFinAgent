package com.smartfinagent.controller;

import com.smartfinagent.dto.BudgetAlertsCheckResponse;
import com.smartfinagent.dto.BudgetResponse;
import com.smartfinagent.dto.BudgetUtilizationResponse;
import com.smartfinagent.dto.CreateBudgetRequest;
import com.smartfinagent.dto.UpdateBudgetRequest;
import com.smartfinagent.security.CurrentUserProvider;
import com.smartfinagent.service.BudgetService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/budgets")
public class BudgetController {

    private final BudgetService budgetService;
    private final CurrentUserProvider currentUserProvider;

    public BudgetController(BudgetService budgetService, CurrentUserProvider currentUserProvider) {
        this.budgetService = budgetService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping
    public ResponseEntity<BudgetResponse> createBudget(@Valid @RequestBody CreateBudgetRequest request) {
        String userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED).body(budgetService.createBudget(userId, request));
    }

    @GetMapping
    public ResponseEntity<List<BudgetResponse>> getBudgets(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month
    ) {
        String userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.ok(budgetService.getBudgets(userId, AnalyticsController.toYearMonth(year, month)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<BudgetResponse> getBudgetById(@PathVariable UUID id) {
        String userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.ok(budgetService.getBudgetById(userId, id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<BudgetResponse> updateBudget(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateBudgetRequest request
    ) {
        String userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.ok(budgetService.updateBudget(userId, id, request));
    }

    @GetMapping("/utilization")
    public ResponseEntity<List<BudgetUtilizationResponse>> getBudgetUtilization(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month
    ) {
        String userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.ok(
                budgetService.getBudgetUtilization(userId, AnalyticsController.toYearMonth(year, month)));
    }

    @PostMapping("/alerts/check")
    public ResponseEntity<BudgetAlertsCheckResponse> checkBudgetAlerts(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month
    ) {
        String userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.ok(
                budgetService.checkBudgetAlerts(userId, AnalyticsController.toYearMonth(year, month)));
    }
}
