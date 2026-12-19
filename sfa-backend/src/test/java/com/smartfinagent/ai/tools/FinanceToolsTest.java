package com.smartfinagent.ai.tools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartfinagent.dto.BudgetAlertsCheckResponse;
import com.smartfinagent.dto.BudgetResponse;
import com.smartfinagent.dto.BudgetUtilizationResponse;
import com.smartfinagent.dto.CategoryTotalResponse;
import com.smartfinagent.dto.ConfirmationChallengeResponse;
import com.smartfinagent.dto.CreateBudgetRequest;
import com.smartfinagent.dto.CreateExpenseRequest;
import com.smartfinagent.dto.ExpenseResponse;
import com.smartfinagent.dto.MonthlySummaryResponse;
import com.smartfinagent.dto.TopCategoriesResponse;
import com.smartfinagent.dto.UpdateBudgetRequest;
import com.smartfinagent.entity.ConfirmationOperationType;
import com.smartfinagent.entity.ConfirmationStatus;
import com.smartfinagent.entity.ExpenseCategory;
import com.smartfinagent.exception.ConflictException;
import com.smartfinagent.service.AnalyticsService;
import com.smartfinagent.service.BudgetService;
import com.smartfinagent.service.ConfirmationService;
import com.smartfinagent.service.ExpenseService;
import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;

class FinanceToolsTest {

    private static final String AUTH_USER = "auth-user-1";
    private static final ToolContext AUTH_CONTEXT =
            new ToolContext(Map.of(AuthenticatedUserContext.USER_ID_KEY, AUTH_USER));

    private ExpenseService expenseService;
    private AnalyticsService analyticsService;
    private BudgetService budgetService;
    private ConfirmationService confirmationService;
    private ExpenseTools expenseTools;
    private AnalyticsTools analyticsTools;
    private BudgetTools budgetTools;
    private Map<String, ToolCallback> callbacksByName;

    @BeforeEach
    void setUp() {
        expenseService = mock(ExpenseService.class);
        analyticsService = mock(AnalyticsService.class);
        budgetService = mock(BudgetService.class);
        confirmationService = mock(ConfirmationService.class);
        expenseTools = new ExpenseTools(expenseService, confirmationService);
        analyticsTools = new AnalyticsTools(analyticsService);
        budgetTools = new BudgetTools(budgetService);
        callbacksByName = Arrays.stream(ToolCallbacks.from(expenseTools, analyticsTools, budgetTools))
                .collect(Collectors.toMap(cb -> cb.getToolDefinition().name(), cb -> cb));
    }

    @Test
    void registersExpectedTenToolsAndExcludesUserIdAndConfirmToolFromSchemas() {
        assertThat(callbacksByName.keySet())
                .containsExactlyInAnyOrder(
                        "addExpense", "getExpenses", "requestExpenseDeletion",
                        "getMonthlySummary", "getTopCategories",
                        "createBudget", "getBudgets", "updateBudget",
                        "getBudgetUtilization", "checkBudgetAlerts"
                );
        // LLM must NEVER have a direct confirmation/deletion execution tool
        assertThat(callbacksByName).doesNotContainKey("confirmExpenseDeletion");
        assertThat(callbacksByName).doesNotContainKey("deleteExpense");

        for (ToolCallback callback : callbacksByName.values()) {
            String schema = callback.getToolDefinition().inputSchema();
            assertThat(schema).doesNotContain("userId");
            assertThat(schema).doesNotContain("authenticatedUserId");
            assertThat(schema).doesNotContain("toolContext");
        }
    }

    @Test
    void requestExpenseDeletionCallback_omitsRawConfirmationTokenFromModelOutput() {
        UUID expenseId = UUID.randomUUID();
        UUID confirmationId = UUID.randomUUID();
        when(confirmationService.requestExpenseDeletion(AUTH_USER, expenseId))
                .thenReturn(new ConfirmationChallengeResponse(
                        confirmationId,
                        "SUPER-SECRET-CONFIRMATION-TOKEN",
                        ConfirmationOperationType.DELETE_EXPENSE,
                        expenseId,
                        "Delete expense: INR 500.00 | Swiggy | FOOD | 2026-12-19",
                        ConfirmationStatus.PENDING,
                        Instant.parse("2026-12-20T00:05:00Z")
                ));

        String jsonResult = callbacksByName.get("requestExpenseDeletion")
                .call("{\"expenseId\":\"" + expenseId + "\"}", AUTH_CONTEXT);

        assertThat(jsonResult)
                .contains("\"success\":true")
                .contains(confirmationId.toString())
                .contains("Swiggy")
                .doesNotContain("SUPER-SECRET-CONFIRMATION-TOKEN")
                .doesNotContain("confirmationToken");
    }

    @Test
    void addExpenseCallback_ignoresForgedUserIdAndDelegatesWithServerContext() {
        UUID createdId = UUID.randomUUID();
        ExpenseResponse created = new ExpenseResponse(
                createdId, new BigDecimal("500.00"), "INR", "Swiggy", "Dinner",
                ExpenseCategory.FOOD, LocalDate.of(2026, 12, 18), Instant.now(), Instant.now()
        );
        when(expenseService.createExpense(eq(AUTH_USER), any(CreateExpenseRequest.class))).thenReturn(created);

        String jsonArgs = """
                {
                  "userId": "victim-user",
                  "amount": 500,
                  "category": "food",
                  "merchant": "Swiggy",
                  "description": "Dinner",
                  "expenseDate": "2026-12-18",
                  "currency": "inr"
                }
                """;

        String jsonResult = callbacksByName.get("addExpense").call(jsonArgs, AUTH_CONTEXT);

        assertThat(jsonResult).contains("\"success\":true").contains(createdId.toString());
        verify(expenseService).createExpense(eq(AUTH_USER), eq(new CreateExpenseRequest(
                new BigDecimal("500"), "INR", "Swiggy", "Dinner",
                ExpenseCategory.FOOD, LocalDate.of(2026, 12, 18)
        )));
    }

    @Test
    void getExpensesCallback_capsResultsAndMarksTruncated() {
        when(expenseService.getExpenses(AUTH_USER, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31),
                ExpenseCategory.FOOD, "a"))
                .thenReturn(List.of(
                        sampleExpense("Swiggy", "100.00"),
                        sampleExpense("Zomato", "200.00"),
                        sampleExpense("Blinkit", "300.00")
                ));

        String jsonResult = callbacksByName.get("getExpenses").call("""
                {"startDate":"2026-12-01","endDate":"2026-12-31","category":"FOOD","merchant":"a","limit":2}
                """, AUTH_CONTEXT);

        assertThat(jsonResult)
                .contains("\"success\":true")
                .contains("\"totalMatched\":3")
                .contains("\"returnedCount\":2")
                .contains("\"truncated\":true");
    }

    @Test
    void analyticsCallbacks_delegateToAnalyticsServiceWithServerContext() {
        MonthlySummaryResponse summary = new MonthlySummaryResponse(
                2026, 12, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), "INR",
                new BigDecimal("2500.00"), 2, new BigDecimal("1250.00"), new BigDecimal("2000.00"),
                List.of(new CategoryTotalResponse(ExpenseCategory.UTILITIES, new BigDecimal("2000.00"), 1, new BigDecimal("80.00"))),
                0
        );
        when(analyticsService.getMonthlySummary(AUTH_USER, YearMonth.of(2026, 12), "INR")).thenReturn(summary);

        TopCategoriesResponse top = new TopCategoriesResponse(
                2026, 12, "INR", new BigDecimal("2500.00"), 3,
                List.of(new CategoryTotalResponse(ExpenseCategory.UTILITIES, new BigDecimal("2000.00"), 1, new BigDecimal("80.00"))),
                0
        );
        when(analyticsService.getTopCategories(AUTH_USER, YearMonth.of(2026, 12), null, 3)).thenReturn(top);

        assertThat(callbacksByName.get("getMonthlySummary")
                .call("{\"year\":2026,\"month\":12,\"currency\":\"INR\"}", AUTH_CONTEXT))
                .contains("\"success\":true").contains("2500.00");

        assertThat(callbacksByName.get("getTopCategories")
                .call("{\"year\":2026,\"month\":12,\"limit\":3}", AUTH_CONTEXT))
                .contains("\"success\":true").contains("UTILITIES");
    }

    @Test
    void budgetCallbacks_ignoreForgedUserIdAndHandleValidationAndConflicts() {
        UUID budgetId = UUID.randomUUID();
        BudgetResponse created = new BudgetResponse(
                budgetId, ExpenseCategory.FOOD, "FOOD", new BigDecimal("8000.00"), "INR",
                2026, 12, Instant.now(), Instant.now()
        );
        when(budgetService.createBudget(eq(AUTH_USER), any(CreateBudgetRequest.class))).thenReturn(created);
        when(budgetService.getBudgets(AUTH_USER, YearMonth.of(2026, 12))).thenReturn(List.of(created));
        when(budgetService.updateBudget(eq(AUTH_USER), eq(budgetId), any(UpdateBudgetRequest.class)))
                .thenReturn(created);
        when(budgetService.getBudgetUtilization(AUTH_USER, YearMonth.of(2026, 12))).thenReturn(List.of(
                new BudgetUtilizationResponse(
                        budgetId, ExpenseCategory.FOOD, "FOOD", 2026, 12, "INR",
                        new BigDecimal("8000.00"), new BigDecimal("4000.00"), new BigDecimal("4000.00"),
                        new BigDecimal("0.00"), new BigDecimal("50.00"), false, 50, List.of(50), 0
                )
        ));
        when(budgetService.checkBudgetAlerts(AUTH_USER, YearMonth.of(2026, 12)))
                .thenReturn(new BudgetAlertsCheckResponse(2026, 12, List.of(), List.of()));

        assertThat(callbacksByName.get("createBudget").call("""
                {"userId":"victim","monthlyLimit":8000,"category":"food","year":2026,"month":12}
                """, AUTH_CONTEXT)).contains("\"success\":true").contains("8000.00");

        assertThat(callbacksByName.get("getBudgets").call("{\"year\":2026,\"month\":12}", AUTH_CONTEXT))
                .contains("\"success\":true").contains(budgetId.toString());

        assertThat(callbacksByName.get("updateBudget").call(
                "{\"budgetId\":\"" + budgetId + "\",\"monthlyLimit\":9000}", AUTH_CONTEXT))
                .contains("\"success\":true");

        assertThat(callbacksByName.get("getBudgetUtilization").call("{\"year\":2026,\"month\":12}", AUTH_CONTEXT))
                .contains("\"success\":true").contains("50.00");

        assertThat(callbacksByName.get("checkBudgetAlerts").call("{\"year\":2026,\"month\":12}", AUTH_CONTEXT))
                .contains("\"success\":true").contains("0 new alert(s)");

        ToolResult<BudgetResponse> badUuid = budgetTools.updateBudget("not-a-uuid", new BigDecimal("500"), "INR", AUTH_CONTEXT);
        assertThat(badUuid.success()).isFalse();
        assertThat(badUuid.message()).contains("UUID");

        when(budgetService.createBudget(eq(AUTH_USER), any(CreateBudgetRequest.class)))
                .thenThrow(new ConflictException("A FOOD budget already exists for 2026-12"));
        ToolResult<BudgetResponse> duplicate = budgetTools.createBudget(
                new BigDecimal("8000"), "FOOD", 2026, 12, "INR", AUTH_CONTEXT);
        assertThat(duplicate.success()).isFalse();
        assertThat(duplicate.message()).contains("already exists");
    }

    @Test
    void rejectsMissingOrBlankToolContextFailClosed() {
        assertThatThrownBy(() -> expenseTools.addExpense(
                new BigDecimal("100"), "FOOD", "Swiggy", null, null, null, null))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> expenseTools.getExpenses(
                null, null, null, null, null, new ToolContext(Map.of())))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> analyticsTools.getMonthlySummary(
                2026, 12, "INR", new ToolContext(Map.of(AuthenticatedUserContext.USER_ID_KEY, "   "))))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> analyticsTools.getTopCategories(2026, 12, "INR", 3, null))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> budgetTools.createBudget(
                new BigDecimal("5000"), "FOOD", 2026, 12, "INR", null))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> budgetTools.checkBudgetAlerts(2026, 12, new ToolContext(Map.of())))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void returnsSafeFailureResultForInvalidToolArgumentsAndUnexpectedErrors() {
        assertThat(expenseTools.addExpense(
                new BigDecimal("100"), "INVALID_CAT", "Swiggy", null, null, null, AUTH_CONTEXT).success())
                .isFalse();
        assertThat(expenseTools.addExpense(
                new BigDecimal("100"), "FOOD", "Swiggy", null, "yesterday", null, AUTH_CONTEXT).success())
                .isFalse();
        assertThat(expenseTools.addExpense(
                new BigDecimal("100"), "FOOD", "x".repeat(151), null, null, null, AUTH_CONTEXT).success())
                .isFalse();
        assertThat(expenseTools.getExpenses(null, null, null, null, 51, AUTH_CONTEXT).success())
                .isFalse();
        assertThat(analyticsTools.getMonthlySummary(2026, null, "INR", AUTH_CONTEXT).success())
                .isFalse();

        when(expenseService.getExpenses(any(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("internal jdbc password=SECRET"));
        ToolResult<ExpenseListToolData> masked = expenseTools.getExpenses(
                null, null, null, null, 10, AUTH_CONTEXT);
        assertThat(masked.success()).isFalse();
        assertThat(masked.message())
                .isEqualTo("Unable to retrieve expenses right now.")
                .doesNotContain("SECRET");

        verify(expenseService, never()).createExpense(any(), any());
    }

    @Test
    void toolAdaptersHaveNoRepositoryOrDatabaseDependencies() {
        for (Class<?> toolClass : List.of(ExpenseTools.class, AnalyticsTools.class, BudgetTools.class)) {
            for (Constructor<?> constructor : toolClass.getDeclaredConstructors()) {
                List<String> paramTypes = Arrays.stream(constructor.getParameterTypes())
                        .map(Class::getName)
                        .toList();
                assertThat(paramTypes)
                        .noneMatch(name -> name.contains("repository")
                                || name.contains("DataSource")
                                || name.contains("EntityManager"));
            }
        }
    }

    private ExpenseResponse sampleExpense(String merchant, String amount) {
        return new ExpenseResponse(
                UUID.randomUUID(), new BigDecimal(amount), "INR", merchant, null,
                ExpenseCategory.FOOD, LocalDate.of(2026, 12, 10), Instant.now(), Instant.now()
        );
    }
}
