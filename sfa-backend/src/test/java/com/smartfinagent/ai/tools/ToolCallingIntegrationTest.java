package com.smartfinagent.ai.tools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.smartfinagent.dto.ConfirmationChallengeResponse;
import com.smartfinagent.dto.ConfirmationExecutionResponse;
import com.smartfinagent.entity.ConfirmationStatus;
import com.smartfinagent.entity.Expense;
import com.smartfinagent.exception.ConfirmationException;
import com.smartfinagent.exception.ResourceNotFoundException;
import com.smartfinagent.repository.BudgetAlertEventRepository;
import com.smartfinagent.repository.ExpenseRepository;
import com.smartfinagent.service.ConfirmationService;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ToolCallingIntegrationTest {

    @Autowired
    private ExpenseTools expenseTools;

    @Autowired
    private AnalyticsTools analyticsTools;

    @Autowired
    private BudgetTools budgetTools;

    @Autowired
    private ExpenseRepository expenseRepository;

    @Autowired
    private BudgetAlertEventRepository budgetAlertEventRepository;

    @Autowired
    private ConfirmationService confirmationService;

    private Map<String, ToolCallback> callbacks;

    @BeforeEach
    void setUp() {
        callbacks = Arrays.stream(ToolCallbacks.from(expenseTools, analyticsTools, budgetTools))
                .collect(Collectors.toMap(cb -> cb.getToolDefinition().name(), cb -> cb));
    }

    @Test
    void endToEndToolFlow_persistsCalculatesAndEnforcesStrictUserIsolation() {
        ToolContext userAContext = new ToolContext(Map.of(AuthenticatedUserContext.USER_ID_KEY, "tool-user-a"));
        ToolContext userBContext = new ToolContext(Map.of(AuthenticatedUserContext.USER_ID_KEY, "tool-user-b"));

        // Even if model JSON tries to supply userId="tool-user-b", server ToolContext wins.
        String addFood = callbacks.get("addExpense").call("""
                {
                  "userId": "tool-user-b",
                  "amount": 500,
                  "category": "FOOD",
                  "merchant": "Swiggy",
                  "expenseDate": "2026-12-10"
                }
                """, userAContext);
        String addUtilities = callbacks.get("addExpense").call("""
                {
                  "amount": 2000.50,
                  "category": "UTILITIES",
                  "merchant": "Electricity",
                  "expenseDate": "2026-12-12"
                }
                """, userAContext);
        String addUserBOther = callbacks.get("addExpense").call("""
                {
                  "amount": 9999.00,
                  "category": "SHOPPING",
                  "merchant": "Mall",
                  "expenseDate": "2026-12-15"
                }
                """, userBContext);

        assertThat(addFood).contains("\"success\":true").contains("500.00");
        assertThat(addUtilities).contains("\"success\":true").contains("2000.50");
        assertThat(addUserBOther).contains("\"success\":true").contains("9999.00");

        assertThat(expenseRepository.findByUserIdOrderByExpenseDateDescCreatedAtDesc("tool-user-a")).hasSize(2);
        assertThat(expenseRepository.findByUserIdOrderByExpenseDateDescCreatedAtDesc("tool-user-b")).hasSize(1);

        // User A sees only their 2 expenses
        String userAExpenses = callbacks.get("getExpenses").call("""
                {"startDate":"2026-12-01","endDate":"2026-12-31"}
                """, userAContext);
        assertThat(userAExpenses)
                .contains("\"success\":true")
                .contains("\"totalMatched\":2")
                .contains("Swiggy")
                .contains("Electricity")
                .doesNotContain("Mall")
                .doesNotContain("9999.00");

        // Monthly summary calculated by Java strictly for User A
        String userASummary = callbacks.get("getMonthlySummary").call("""
                {"year":2026,"month":12}
                """, userAContext);
        assertThat(userASummary)
                .contains("\"success\":true")
                .contains("\"totalSpent\":2500.50")
                .contains("\"transactionCount\":2")
                .contains("\"largestExpense\":2000.50")
                .doesNotContain("9999.00");

        // User B summary strictly isolated
        String userBSummary = callbacks.get("getMonthlySummary").call("""
                {"year":2026,"month":12}
                """, userBContext);
        assertThat(userBSummary)
                .contains("\"success\":true")
                .contains("\"totalSpent\":9999.00")
                .contains("\"transactionCount\":1")
                .doesNotContain("2500.50");

        // Top categories ranked by total descending
        String userATop = callbacks.get("getTopCategories").call("""
                {"year":2026,"month":12,"limit":1}
                """, userAContext);
        assertThat(userATop)
                .contains("\"success\":true")
                .contains("UTILITIES")
                .contains("2000.50")
                .doesNotContain("\"category\":\"FOOD\"");
    }

    @Test
    void endToEndBudgetFlow_tracksOverrunDeduplicatesAlertsAndIsolatesUsers() {
        ToolContext userAContext = new ToolContext(Map.of(AuthenticatedUserContext.USER_ID_KEY, "budget-tool-a"));
        ToolContext userBContext = new ToolContext(Map.of(AuthenticatedUserContext.USER_ID_KEY, "budget-tool-b"));

        // Create FOOD budget of ₹8,000 and duplicate check
        assertThat(callbacks.get("createBudget").call("""
                {"monthlyLimit":8000,"category":"FOOD","year":2026,"month":12}
                """, userAContext)).contains("\"success\":true").contains("8000.00");

        assertThat(callbacks.get("createBudget").call("""
                {"monthlyLimit":9000,"category":"FOOD","year":2026,"month":12}
                """, userAContext)).contains("\"success\":false").contains("already exists");

        // Spend ₹9,000 on FOOD -> 112.50% utilization, ₹1,000 overrun
        assertThat(callbacks.get("addExpense").call("""
                {"amount":9000,"category":"FOOD","merchant":"Catering","expenseDate":"2026-12-10"}
                """, userAContext)).contains("\"success\":true");

        String utilization = callbacks.get("getBudgetUtilization").call("""
                {"year":2026,"month":12}
                """, userAContext);
        assertThat(utilization)
                .contains("\"success\":true")
                .contains("\"utilizationPercent\":112.50")
                .contains("\"overBudget\":true")
                .contains("\"overrunAmount\":1000.00")
                .contains("\"reachedThresholds\":[50,75,90,100]");

        // First alert check creates 4 threshold events (50, 75, 90, 100)
        String firstCheck = callbacks.get("checkBudgetAlerts").call("""
                {"year":2026,"month":12}
                """, userAContext);
        assertThat(firstCheck)
                .contains("\"success\":true")
                .contains("4 new alert(s) and 4 active alert(s)");

        // Second check triggers 0 new alerts while preserving 4 active alerts
        String secondCheck = callbacks.get("checkBudgetAlerts").call("""
                {"year":2026,"month":12}
                """, userAContext);
        assertThat(secondCheck)
                .contains("\"success\":true")
                .contains("0 new alert(s) and 4 active alert(s)");

        assertThat(budgetAlertEventRepository
                .findByUserIdAndBudgetMonthOrderByTriggeredAtAscThresholdPercentAsc(
                        "budget-tool-a", LocalDate.of(2026, 12, 1)))
                .hasSize(4);

        // User B sees no budgets or alerts from User A
        assertThat(callbacks.get("getBudgets").call("""
                {"year":2026,"month":12}
                """, userBContext)).contains("\"success\":true").contains("Retrieved 0 budgets.");
        assertThat(callbacks.get("checkBudgetAlerts").call("""
                {"year":2026,"month":12}
                """, userBContext)).contains("\"success\":true").contains("0 new alert(s) and 0 active alert(s)");
    }

    @Test
    void endToEndSafeDeletionFlow_requiresOutOfBandTokenAndPreventsReplayAndIdor() {
        String userA = "delete-user-a";
        String userB = "delete-user-b";
        ToolContext userAContext = new ToolContext(Map.of(AuthenticatedUserContext.USER_ID_KEY, userA));

        assertThat(callbacks.get("addExpense").call("""
                {"amount":500,"category":"FOOD","merchant":"Swiggy","expenseDate":"2026-12-19"}
                """, userAContext)).contains("\"success\":true");

        Expense saved = expenseRepository.findByUserIdOrderByExpenseDateDescCreatedAtDesc(userA).get(0);

        // Tool only stages confirmation; never exposes token and never deletes the record
        String toolStageResult = callbacks.get("requestExpenseDeletion")
                .call("{\"expenseId\":\"" + saved.getId() + "\"}", userAContext);
        assertThat(toolStageResult)
                .contains("\"success\":true")
                .contains("NOT been deleted yet")
                .doesNotContain("confirmationToken");
        assertThat(expenseRepository.findByIdAndUserId(saved.getId(), userA)).isPresent();

        // Trusted server/UI flow issues challenge with opaque token
        ConfirmationChallengeResponse challenge = confirmationService.requestExpenseDeletion(userA, saved.getId());

        // Cross-user attempt fails
        assertThatThrownBy(() -> confirmationService.confirmExpenseDeletion(
                userB, challenge.confirmationId(), challenge.confirmationToken()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(expenseRepository.findByIdAndUserId(saved.getId(), userA)).isPresent();

        // Wrong token fails
        assertThatThrownBy(() -> confirmationService.confirmExpenseDeletion(
                userA, challenge.confirmationId(), "wrong-token"))
                .isInstanceOf(ConfirmationException.class);
        assertThat(expenseRepository.findByIdAndUserId(saved.getId(), userA)).isPresent();

        // Valid confirmation atomically consumes and deletes
        ConfirmationExecutionResponse executed = confirmationService.confirmExpenseDeletion(
                userA, challenge.confirmationId(), challenge.confirmationToken());
        assertThat(executed.status()).isEqualTo(ConfirmationStatus.CONSUMED);
        assertThat(expenseRepository.findByIdAndUserId(saved.getId(), userA)).isEmpty();

        // Replay rejected
        assertThatThrownBy(() -> confirmationService.confirmExpenseDeletion(
                userA, challenge.confirmationId(), challenge.confirmationToken()))
                .isInstanceOf(ConfirmationException.class)
                .hasMessageContaining("already been used");
    }
}
