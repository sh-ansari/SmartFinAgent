package com.smartfinagent.controller;

import com.smartfinagent.dto.ConfirmationChallengeResponse;
import com.smartfinagent.dto.CreateExpenseRequest;
import com.smartfinagent.dto.ExpenseResponse;
import com.smartfinagent.dto.UpdateExpenseRequest;
import com.smartfinagent.entity.ExpenseCategory;
import com.smartfinagent.security.CurrentUserProvider;
import com.smartfinagent.service.ConfirmationService;
import com.smartfinagent.service.ExpenseService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/expenses")
public class ExpenseController {

    private final ExpenseService expenseService;
    private final ConfirmationService confirmationService;
    private final CurrentUserProvider currentUserProvider;

    public ExpenseController(
            ExpenseService expenseService,
            ConfirmationService confirmationService,
            CurrentUserProvider currentUserProvider
    ) {
        this.expenseService = expenseService;
        this.confirmationService = confirmationService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping
    public ResponseEntity<ExpenseResponse> createExpense(@Valid @RequestBody CreateExpenseRequest request) {
        String userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED).body(expenseService.createExpense(userId, request));
    }

    @GetMapping
    public ResponseEntity<List<ExpenseResponse>> getExpenses(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) ExpenseCategory category,
            @RequestParam(required = false) String merchant
    ) {
        String userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.ok(expenseService.getExpenses(userId, startDate, endDate, category, merchant));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ExpenseResponse> getExpenseById(@PathVariable UUID id) {
        String userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.ok(expenseService.getExpenseById(userId, id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ExpenseResponse> updateExpense(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateExpenseRequest request
    ) {
        String userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.ok(expenseService.updateExpense(userId, id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ConfirmationChallengeResponse> requestDeleteExpense(@PathVariable UUID id) {
        // Destructive deletion never executes directly; returns a confirmation challenge instead.
        String userId = currentUserProvider.getCurrentUserId();
        ConfirmationChallengeResponse challenge = confirmationService.requestExpenseDeletion(userId, id);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(challenge);
    }
}
