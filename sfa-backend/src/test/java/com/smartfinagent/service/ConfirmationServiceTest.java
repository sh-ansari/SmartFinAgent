package com.smartfinagent.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartfinagent.dto.ConfirmationChallengeResponse;
import com.smartfinagent.dto.ConfirmationExecutionResponse;
import com.smartfinagent.dto.ConfirmationSummaryResponse;
import com.smartfinagent.entity.Confirmation;
import com.smartfinagent.entity.ConfirmationOperationType;
import com.smartfinagent.entity.ConfirmationStatus;
import com.smartfinagent.entity.Expense;
import com.smartfinagent.entity.ExpenseCategory;
import com.smartfinagent.exception.ConfirmationException;
import com.smartfinagent.exception.ResourceNotFoundException;
import com.smartfinagent.repository.ConfirmationRepository;
import com.smartfinagent.repository.ExpenseRepository;
import com.smartfinagent.util.MoneyConstants;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ConfirmationServiceTest {

    private static final String USER_ID = "user-123";
    private static final Instant NOW = Instant.parse("2026-12-20T00:00:00Z");

    @Mock
    private ConfirmationRepository confirmationRepository;
    @Mock
    private ExpenseRepository expenseRepository;

    private ConfirmationService confirmationService;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(NOW, MoneyConstants.DEFAULT_ZONE_ID);
        confirmationService = new ConfirmationService(confirmationRepository, expenseRepository, fixedClock, 300);
    }

    @Test
    void requestExpenseDeletion_storesSha256HashNotRawTokenAndSetsExpiry() {
        UUID expenseId = UUID.randomUUID();
        Expense expense = spy(new Expense(
                USER_ID, new BigDecimal("500.00"), "INR", "Swiggy", "Dinner",
                ExpenseCategory.FOOD, LocalDate.of(2026, 12, 19)));
        when(expense.getId()).thenReturn(expenseId);
        when(expenseRepository.findByIdAndUserId(expenseId, USER_ID)).thenReturn(Optional.of(expense));
        when(confirmationRepository.save(any(Confirmation.class))).thenAnswer(inv -> {
            Confirmation c = inv.getArgument(0);
            Confirmation spy = spy(c);
            when(spy.getId()).thenReturn(UUID.randomUUID());
            return spy;
        });

        ConfirmationChallengeResponse challenge = confirmationService.requestExpenseDeletion(USER_ID, expenseId);

        ArgumentCaptor<Confirmation> captor = ArgumentCaptor.forClass(Confirmation.class);
        verify(confirmationRepository).save(captor.capture());
        Confirmation persisted = captor.getValue();

        assertThat(challenge.confirmationToken()).isNotBlank().hasSizeGreaterThanOrEqualTo(40);
        assertThat(persisted.getTokenHash())
                .isEqualTo(ConfirmationService.sha256Hex(challenge.confirmationToken()))
                .isNotEqualTo(challenge.confirmationToken());
        assertThat(challenge.status()).isEqualTo(ConfirmationStatus.PENDING);
        assertThat(challenge.operationType()).isEqualTo(ConfirmationOperationType.DELETE_EXPENSE);
        assertThat(challenge.transactionId()).isEqualTo(expenseId);
        assertThat(challenge.expiresAt()).isEqualTo(NOW.plusSeconds(300));
        assertThat(challenge.summary()).contains("INR 500.00").contains("Swiggy").contains("FOOD");
    }

    @Test
    void confirmExpenseDeletion_consumesAtomicallyAndDeletesOwnedExpense() {
        UUID confirmationId = UUID.randomUUID();
        UUID expenseId = UUID.randomUUID();
        String rawToken = "valid-opaque-token";
        String tokenHash = ConfirmationService.sha256Hex(rawToken);

        Confirmation consumedConfirmation = spy(new Confirmation(
                USER_ID, expenseId, ConfirmationOperationType.DELETE_EXPENSE,
                tokenHash, "Delete expense", NOW.minusSeconds(60), NOW.plusSeconds(240)));
        when(consumedConfirmation.getId()).thenReturn(confirmationId);

        Expense expense = spy(new Expense(
                USER_ID, new BigDecimal("500.00"), "INR", "Swiggy", null,
                ExpenseCategory.FOOD, LocalDate.of(2026, 12, 19)));
        when(expense.getId()).thenReturn(expenseId);

        when(confirmationRepository.consumePendingConfirmation(
                confirmationId, USER_ID, ConfirmationOperationType.DELETE_EXPENSE, tokenHash, NOW))
                .thenReturn(1);
        when(confirmationRepository.findByIdAndUserId(confirmationId, USER_ID))
                .thenReturn(Optional.of(consumedConfirmation));
        when(expenseRepository.findByIdAndUserId(expenseId, USER_ID))
                .thenReturn(Optional.of(expense));

        ConfirmationExecutionResponse execution = confirmationService.confirmExpenseDeletion(
                USER_ID, confirmationId, rawToken);

        assertThat(execution.confirmationId()).isEqualTo(confirmationId);
        assertThat(execution.transactionId()).isEqualTo(expenseId);
        assertThat(execution.status()).isEqualTo(ConfirmationStatus.CONSUMED);
        assertThat(execution.executedAt()).isEqualTo(NOW);
        verify(expenseRepository).delete(expense);
    }

    @Test
    void confirmExpenseDeletion_rejectsUnauthorizedExpiredMismatchedWrongTokenAndReplayed() {
        UUID confirmationId = UUID.randomUUID();
        UUID expenseId = UUID.randomUUID();
        String rawToken = "real-token";
        String realHash = ConfirmationService.sha256Hex(rawToken);

        // Unauthorized / missing confirmation
        when(confirmationRepository.consumePendingConfirmation(any(), any(), any(), any(), any())).thenReturn(0);
        when(confirmationRepository.findByIdAndUserId(confirmationId, USER_ID)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> confirmationService.confirmExpenseDeletion(USER_ID, confirmationId, rawToken))
                .isInstanceOf(ResourceNotFoundException.class);

        // Expired confirmation
        Confirmation expired = new Confirmation(
                USER_ID, expenseId, ConfirmationOperationType.DELETE_EXPENSE,
                realHash, "summary", NOW.minusSeconds(600), NOW.minusSeconds(1));
        when(confirmationRepository.findByIdAndUserId(confirmationId, USER_ID)).thenReturn(Optional.of(expired));
        assertThatThrownBy(() -> confirmationService.confirmExpenseDeletion(USER_ID, confirmationId, rawToken))
                .isInstanceOf(ConfirmationException.class)
                .hasMessageContaining("expired");

        // Wrong token
        Confirmation pending = new Confirmation(
                USER_ID, expenseId, ConfirmationOperationType.DELETE_EXPENSE,
                realHash, "summary", NOW.minusSeconds(10), NOW.plusSeconds(200));
        when(confirmationRepository.findByIdAndUserId(confirmationId, USER_ID)).thenReturn(Optional.of(pending));
        assertThatThrownBy(() -> confirmationService.confirmExpenseDeletion(USER_ID, confirmationId, "wrong-token"))
                .isInstanceOf(ConfirmationException.class)
                .hasMessageContaining("Invalid confirmation token");

        // Mismatched operation type
        Confirmation budgetConfirm = new Confirmation(
                USER_ID, expenseId, ConfirmationOperationType.DELETE_BUDGET,
                realHash, "summary", NOW.minusSeconds(10), NOW.plusSeconds(200));
        when(confirmationRepository.findByIdAndUserId(confirmationId, USER_ID)).thenReturn(Optional.of(budgetConfirm));
        assertThatThrownBy(() -> confirmationService.confirmExpenseDeletion(USER_ID, confirmationId, rawToken))
                .isInstanceOf(ConfirmationException.class)
                .hasMessageContaining("does not match");

        // Already consumed (replay)
        Confirmation alreadyConsumed = spy(pending);
        when(alreadyConsumed.getStatus()).thenReturn(ConfirmationStatus.CONSUMED);
        when(confirmationRepository.findByIdAndUserId(confirmationId, USER_ID))
                .thenReturn(Optional.of(alreadyConsumed));
        assertThatThrownBy(() -> confirmationService.confirmExpenseDeletion(USER_ID, confirmationId, rawToken))
                .isInstanceOf(ConfirmationException.class)
                .hasMessageContaining("already been used");

        verify(expenseRepository, never()).delete(any());
    }

    @Test
    void confirmExpenseDeletion_throwsNotFoundWhenExpenseVanishedBeforeExecution() {
        UUID confirmationId = UUID.randomUUID();
        UUID expenseId = UUID.randomUUID();
        String rawToken = "valid-token";
        String tokenHash = ConfirmationService.sha256Hex(rawToken);
        Confirmation confirmation = new Confirmation(
                USER_ID, expenseId, ConfirmationOperationType.DELETE_EXPENSE,
                tokenHash, "summary", NOW.minusSeconds(10), NOW.plusSeconds(200));

        when(confirmationRepository.consumePendingConfirmation(
                eq(confirmationId), eq(USER_ID), eq(ConfirmationOperationType.DELETE_EXPENSE), eq(tokenHash), eq(NOW)))
                .thenReturn(1);
        when(confirmationRepository.findByIdAndUserId(confirmationId, USER_ID))
                .thenReturn(Optional.of(confirmation));
        when(expenseRepository.findByIdAndUserId(expenseId, USER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> confirmationService.confirmExpenseDeletion(USER_ID, confirmationId, rawToken))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(expenseRepository, never()).delete(any());
    }

    @Test
    void cancelAndListPending_behaveSafely() {
        UUID confirmationId = UUID.randomUUID();
        Confirmation pending = spy(new Confirmation(
                USER_ID, UUID.randomUUID(), ConfirmationOperationType.DELETE_EXPENSE,
                ConfirmationService.sha256Hex("tok"), "summary", NOW, NOW.plusSeconds(300)));
        when(pending.getId()).thenReturn(confirmationId);

        when(confirmationRepository.findByUserIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
                USER_ID, ConfirmationStatus.PENDING, NOW))
                .thenReturn(List.of(pending));
        List<ConfirmationSummaryResponse> list = confirmationService.getPendingConfirmations(USER_ID);
        assertThat(list).hasSize(1);
        assertThat(list.get(0).confirmationId()).isEqualTo(confirmationId);

        when(confirmationRepository.cancelPendingConfirmation(confirmationId, USER_ID)).thenReturn(1);
        when(confirmationRepository.findByIdAndUserId(confirmationId, USER_ID)).thenReturn(Optional.of(pending));
        assertThat(confirmationService.cancelConfirmation(USER_ID, confirmationId).confirmationId())
                .isEqualTo(confirmationId);
    }
}
