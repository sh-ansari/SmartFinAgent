package com.smartfinagent.controller;

import com.smartfinagent.dto.ConfirmOperationRequest;
import com.smartfinagent.dto.ConfirmationChallengeResponse;
import com.smartfinagent.dto.ConfirmationExecutionResponse;
import com.smartfinagent.dto.ConfirmationSummaryResponse;
import com.smartfinagent.security.CurrentUserProvider;
import com.smartfinagent.service.ConfirmationService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/confirmations")
public class ConfirmationController {

    private final ConfirmationService confirmationService;
    private final CurrentUserProvider currentUserProvider;

    public ConfirmationController(
            ConfirmationService confirmationService,
            CurrentUserProvider currentUserProvider
    ) {
        this.confirmationService = confirmationService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping("/pending")
    public ResponseEntity<List<ConfirmationSummaryResponse>> getPendingConfirmations() {
        String userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.ok(confirmationService.getPendingConfirmations(userId));
    }

    @PostMapping("/expenses/{expenseId}")
    public ResponseEntity<ConfirmationChallengeResponse> requestExpenseDeletion(@PathVariable UUID expenseId) {
        String userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(confirmationService.requestExpenseDeletion(userId, expenseId));
    }

    @PostMapping("/{id}")
    public ResponseEntity<ConfirmationExecutionResponse> confirmOperation(
            @PathVariable UUID id,
            @Valid @RequestBody ConfirmOperationRequest request
    ) {
        String userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.ok(
                confirmationService.confirmExpenseDeletion(userId, id, request.confirmationToken()));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<ConfirmationSummaryResponse> cancelConfirmation(@PathVariable UUID id) {
        String userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.ok(confirmationService.cancelConfirmation(userId, id));
    }
}
