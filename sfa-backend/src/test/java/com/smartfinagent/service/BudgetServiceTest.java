package com.smartfinagent.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartfinagent.dto.BudgetAlertsCheckResponse;
import com.smartfinagent.dto.BudgetResponse;
import com.smartfinagent.dto.BudgetUtilizationResponse;
import com.smartfinagent.dto.CreateBudgetRequest;
import com.smartfinagent.dto.UpdateBudgetRequest;
import com.smartfinagent.entity.Budget;
import com.smartfinagent.entity.BudgetAlertEvent;
import com.smartfinagent.entity.Expense;
import com.smartfinagent.entity.ExpenseCategory;
import com.smartfinagent.exception.ConflictException;
import com.smartfinagent.exception.InvalidExpenseException;
import com.smartfinagent.exception.ResourceNotFoundException;
import com.smartfinagent.repository.BudgetAlertEventRepository;
import com.smartfinagent.repository.BudgetRepository;
import com.smartfinagent.repository.ExpenseRepository;
import com.smartfinagent.util.MoneyConstants;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BudgetServiceTest {

    private static final String USER_ID = "user-123";
    // 2026-11-30T20:00:00Z -> 2026-12-01T01:30:00+05:30 in Asia/Kolkata
    private static final Instant FIXED_INSTANT = Instant.parse("2026-11-30T20:00:00Z");
    private static final YearMonth EXPECTED_MONTH = YearMonth.of(2026, 12);

    @Mock
    private BudgetRepository budgetRepository;
    @Mock
    private BudgetAlertEventRepository budgetAlertEventRepository;
    @Mock
    private ExpenseRepository expenseRepository;

    private BudgetService budgetService;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(FIXED_INSTANT, MoneyConstants.DEFAULT_ZONE_ID);
        budgetService = new BudgetService(budgetRepository, budgetAlertEventRepository, expenseRepository, fixedClock);
    }

    @Test
    void createBudget_defaultsToCurrentIstMonthAndOverallScopeWhenCategoryOmitted() {
        when(budgetRepository.existsByUserIdAndScopeKeyAndBudgetMonth(
                USER_ID, Budget.OVERALL_SCOPE_KEY, LocalDate.of(2026, 12, 1)))
                .thenReturn(false);
        when(budgetRepository.save(any(Budget.class))).thenAnswer(inv -> inv.getArgument(0));

        BudgetResponse response = budgetService.createBudget(
                USER_ID, new CreateBudgetRequest(null, new BigDecimal("25000"), null, null));

        assertThat(response.scope()).isEqualTo("OVERALL");
        assertThat(response.category()).isNull();
        assertThat(response.monthlyLimit()).isEqualByComparingTo("25000.00");
        assertThat(response.monthlyLimit().scale()).isEqualTo(2);
        assertThat(response.currency()).isEqualTo("INR");
        assertThat(response.year()).isEqualTo(2026);
        assertThat(response.month()).isEqualTo(12);
    }

    @Test
    void createBudget_rejectsDuplicateScopeForSameUserAndMonth() {
        when(budgetRepository.existsByUserIdAndScopeKeyAndBudgetMonth(
                USER_ID, "FOOD", LocalDate.of(2026, 12, 1)))
                .thenReturn(true);

        assertThatThrownBy(() -> budgetService.createBudget(
                USER_ID, new CreateBudgetRequest(ExpenseCategory.FOOD, new BigDecimal("8000.00"), "INR", EXPECTED_MONTH)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("FOOD");

        verify(budgetRepository, never()).save(any());
    }

    @Test
    void createBudget_rejectsInvalidLimitsCurrencyAndUser() {
        assertThatThrownBy(() -> budgetService.createBudget("  ",
                new CreateBudgetRequest(ExpenseCategory.FOOD, new BigDecimal("8000"), "INR", EXPECTED_MONTH)))
                .isInstanceOf(InvalidExpenseException.class);
        assertThatThrownBy(() -> budgetService.createBudget(USER_ID,
                new CreateBudgetRequest(ExpenseCategory.FOOD, BigDecimal.ZERO, "INR", EXPECTED_MONTH)))
                .isInstanceOf(InvalidExpenseException.class);
        assertThatThrownBy(() -> budgetService.createBudget(USER_ID,
                new CreateBudgetRequest(ExpenseCategory.FOOD, new BigDecimal("100.123"), "INR", EXPECTED_MONTH)))
                .isInstanceOf(InvalidExpenseException.class);
        assertThatThrownBy(() -> budgetService.createBudget(USER_ID,
                new CreateBudgetRequest(ExpenseCategory.FOOD, new BigDecimal("100"), "RUPEE", EXPECTED_MONTH)))
                .isInstanceOf(InvalidExpenseException.class);
        verify(budgetRepository, never()).save(any());
    }

    @Test
    void updateAndDeleteBudget_verifyOwnershipAndCleanupAlerts() {
        UUID budgetId = UUID.randomUUID();
        Budget existing = new Budget(USER_ID, ExpenseCategory.FOOD, new BigDecimal("8000.00"), "INR", EXPECTED_MONTH);
        when(budgetRepository.findByIdAndUserId(budgetId, USER_ID)).thenReturn(Optional.of(existing));
        when(budgetRepository.save(existing)).thenReturn(existing);

        BudgetResponse updated = budgetService.updateBudget(
                USER_ID, budgetId, new UpdateBudgetRequest(new BigDecimal("10000.5"), "INR"));
        assertThat(updated.monthlyLimit()).isEqualByComparingTo("10000.50");

        budgetService.deleteBudget(USER_ID, budgetId);
        verify(budgetAlertEventRepository).deleteByBudgetIdAndUserId(existing.getId(), USER_ID);
        verify(budgetRepository).delete(existing);

        UUID otherId = UUID.randomUUID();
        when(budgetRepository.findByIdAndUserId(otherId, USER_ID)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> budgetService.getBudgetById(USER_ID, otherId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getBudgetUtilization_calculatesOverrunThresholdsAndCurrencyIsolation() {
        Budget foodBudget = new Budget(USER_ID, ExpenseCategory.FOOD, new BigDecimal("8000.00"), "INR", EXPECTED_MONTH);
        Budget overallBudget = new Budget(USER_ID, null, new BigDecimal("20000.00"), "INR", EXPECTED_MONTH);

        when(budgetRepository.findByUserIdAndBudgetMonthOrderByScopeKeyAsc(USER_ID, LocalDate.of(2026, 12, 1)))
                .thenReturn(List.of(foodBudget, overallBudget));
        when(expenseRepository.findByUserIdAndExpenseDateBetweenOrderByExpenseDateDescCreatedAtDesc(
                USER_ID, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)))
                .thenReturn(List.of(
                        new Expense(USER_ID, new BigDecimal("6000.00"), "INR", "Swiggy", null,
                                ExpenseCategory.FOOD, LocalDate.of(2026, 12, 5)),
                        new Expense(USER_ID, new BigDecimal("4000.00"), "INR", "Zomato", null,
                                ExpenseCategory.FOOD, LocalDate.of(2026, 12, 10)),
                        new Expense(USER_ID, new BigDecimal("5000.00"), "INR", "Rent", null,
                                ExpenseCategory.RENT, LocalDate.of(2026, 12, 1)),
                        new Expense(USER_ID, new BigDecimal("50.00"), "USD", "App", null,
                                ExpenseCategory.FOOD, LocalDate.of(2026, 12, 12))
                ));

        List<BudgetUtilizationResponse> results = budgetService.getBudgetUtilization(USER_ID, EXPECTED_MONTH);
        assertThat(results).hasSize(2);

        BudgetUtilizationResponse food = results.get(0);
        assertThat(food.spentAmount()).isEqualByComparingTo("10000.00");
        assertThat(food.remainingAmount()).isEqualByComparingTo("-2000.00");
        assertThat(food.overrunAmount()).isEqualByComparingTo("2000.00");
        assertThat(food.utilizationPercent()).isEqualByComparingTo("125.00");
        assertThat(food.overBudget()).isTrue();
        assertThat(food.highestReachedThreshold()).isEqualTo(100);
        assertThat(food.reachedThresholds()).containsExactly(50, 75, 90, 100);
        assertThat(food.excludedOtherCurrencyCount()).isEqualTo(1);

        BudgetUtilizationResponse overall = results.get(1);
        assertThat(overall.spentAmount()).isEqualByComparingTo("15000.00");
        assertThat(overall.remainingAmount()).isEqualByComparingTo("5000.00");
        assertThat(overall.overrunAmount()).isEqualByComparingTo("0.00");
        assertThat(overall.utilizationPercent()).isEqualByComparingTo("75.00");
        assertThat(overall.overBudget()).isFalse();
        assertThat(overall.highestReachedThreshold()).isEqualTo(75);
        assertThat(overall.reachedThresholds()).containsExactly(50, 75);
        assertThat(overall.excludedOtherCurrencyCount()).isEqualTo(1);
    }

    @Test
    void checkBudgetAlerts_recordsEachThresholdOnceAndDeduplicatesRepeats() {
        Budget spyBudget = org.mockito.Mockito.spy(
                new Budget(USER_ID, ExpenseCategory.FOOD, new BigDecimal("8000.00"), "INR", EXPECTED_MONTH));
        UUID budgetId = UUID.randomUUID();
        when(spyBudget.getId()).thenReturn(budgetId);
        LocalDate normalizedMonth = LocalDate.of(2026, 12, 1);

        when(budgetRepository.findByUserIdAndBudgetMonthOrderByScopeKeyAsc(USER_ID, normalizedMonth))
                .thenReturn(List.of(spyBudget));
        when(expenseRepository.findByUserIdAndExpenseDateBetweenOrderByExpenseDateDescCreatedAtDesc(
                USER_ID, normalizedMonth, LocalDate.of(2026, 12, 31)))
                .thenReturn(List.of(
                        new Expense(USER_ID, new BigDecimal("6400.00"), "INR", "Swiggy", null,
                                ExpenseCategory.FOOD, LocalDate.of(2026, 12, 5))
                ));

        // 80% utilization -> thresholds 50 and 75; 50 was already recorded earlier
        BudgetAlertEvent existing50 = new BudgetAlertEvent(
                budgetId,
                USER_ID,
                normalizedMonth,
                50,
                new BigDecimal("52.00"),
                new BigDecimal("4160.00"),
                new BigDecimal("8000.00"),
                "INR",
                FIXED_INSTANT
        );
        when(budgetAlertEventRepository.findByUserIdAndBudgetMonthOrderByTriggeredAtAscThresholdPercentAsc(
                USER_ID, normalizedMonth))
                .thenReturn(List.of(existing50));
        when(budgetAlertEventRepository.save(any(BudgetAlertEvent.class))).thenAnswer(inv -> inv.getArgument(0));

        BudgetAlertsCheckResponse check = budgetService.checkBudgetAlerts(USER_ID, EXPECTED_MONTH);
        assertThat(check.newlyTriggeredAlerts()).hasSize(1);
        assertThat(check.newlyTriggeredAlerts().get(0).thresholdPercent()).isEqualTo(75);
        assertThat(check.activeAlerts()).hasSize(2);
    }
}
