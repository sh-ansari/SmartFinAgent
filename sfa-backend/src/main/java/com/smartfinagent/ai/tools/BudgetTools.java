package com.smartfinagent.ai.tools;

import com.smartfinagent.dto.BudgetAlertsCheckResponse;
import com.smartfinagent.dto.BudgetResponse;
import com.smartfinagent.dto.BudgetUtilizationResponse;
import com.smartfinagent.dto.CreateBudgetRequest;
import com.smartfinagent.dto.UpdateBudgetRequest;
import com.smartfinagent.entity.ExpenseCategory;
import com.smartfinagent.exception.ConflictException;
import com.smartfinagent.exception.InvalidExpenseException;
import com.smartfinagent.exception.ResourceNotFoundException;
import com.smartfinagent.service.BudgetService;
import com.smartfinagent.util.MoneyConstants;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class BudgetTools {

    private static final Logger log = LoggerFactory.getLogger(BudgetTools.class);

    private final BudgetService budgetService;

    public BudgetTools(BudgetService budgetService) {
        this.budgetService = budgetService;
    }

    @Tool(
            name = "createBudget",
            description = "Creates a monthly budget for the authenticated user. "
                    + "Omit category to create an overall monthly budget."
    )
    public ToolResult<BudgetResponse> createBudget(
            @ToolParam(description = "Positive monthly budget limit with at most 2 decimal places (e.g. 8000 or 15000.50)")
            BigDecimal monthlyLimit,
            @ToolParam(required = false, description = "Optional expense category (omit for overall monthly budget)")
            String category,
            @ToolParam(required = false, description = "Four-digit calendar year (2000-2100); requires month if provided")
            Integer year,
            @ToolParam(required = false, description = "Calendar month (1-12); requires year if provided")
            Integer month,
            @ToolParam(required = false, description = "3-letter uppercase ISO currency code; defaults to INR")
            String currency,
            ToolContext toolContext
    ) {
        String userId = AuthenticatedUserContext.requireUserId(toolContext);
        try {
            ExpenseCategory parsedCategory = ToolInputParser.parseOptionalCategory(category);
            YearMonth targetMonth = ToolInputParser.parseOptionalYearMonth(year, month);
            String normalizedCurrency = currency != null && !currency.isBlank()
                    ? MoneyConstants.normalizeCurrency(currency)
                    : null;

            BudgetResponse created = budgetService.createBudget(
                    userId,
                    new CreateBudgetRequest(parsedCategory, monthlyLimit, normalizedCurrency, targetMonth)
            );
            return ToolResult.ok("Budget created successfully.", created);
        } catch (InvalidExpenseException | ConflictException ex) {
            return ToolResult.failure(ex.getMessage());
        } catch (RuntimeException ex) {
            log.warn("Unexpected error in createBudget tool: type={}", ex.getClass().getSimpleName());
            return ToolResult.failure("Unable to create the budget right now.");
        }
    }

    @Tool(
            name = "getBudgets",
            description = "Retrieves budgets for the authenticated user, optionally filtered by year and month."
    )
    public ToolResult<List<BudgetResponse>> getBudgets(
            @ToolParam(required = false, description = "Four-digit calendar year (2000-2100); requires month if provided")
            Integer year,
            @ToolParam(required = false, description = "Calendar month (1-12); requires year if provided")
            Integer month,
            ToolContext toolContext
    ) {
        String userId = AuthenticatedUserContext.requireUserId(toolContext);
        try {
            YearMonth targetMonth = ToolInputParser.parseOptionalYearMonth(year, month);
            List<BudgetResponse> budgets = budgetService.getBudgets(userId, targetMonth);
            return ToolResult.ok("Retrieved " + budgets.size() + " budgets.", budgets);
        } catch (InvalidExpenseException ex) {
            return ToolResult.failure(ex.getMessage());
        } catch (RuntimeException ex) {
            log.warn("Unexpected error in getBudgets tool: type={}", ex.getClass().getSimpleName());
            return ToolResult.failure("Unable to retrieve budgets right now.");
        }
    }

    @Tool(
            name = "updateBudget",
            description = "Updates the monthly limit (and optionally currency) of an existing budget owned by the authenticated user."
    )
    public ToolResult<BudgetResponse> updateBudget(
            @ToolParam(description = "UUID of the existing budget to update")
            String budgetId,
            @ToolParam(description = "New positive monthly budget limit with at most 2 decimal places")
            BigDecimal monthlyLimit,
            @ToolParam(required = false, description = "3-letter uppercase ISO currency code; defaults to INR")
            String currency,
            ToolContext toolContext
    ) {
        String userId = AuthenticatedUserContext.requireUserId(toolContext);
        try {
            UUID parsedId = ToolInputParser.parseRequiredUuid(budgetId, "budgetId");
            String normalizedCurrency = currency != null && !currency.isBlank()
                    ? MoneyConstants.normalizeCurrency(currency)
                    : null;

            BudgetResponse updated = budgetService.updateBudget(
                    userId,
                    parsedId,
                    new UpdateBudgetRequest(monthlyLimit, normalizedCurrency)
            );
            return ToolResult.ok("Budget updated successfully.", updated);
        } catch (InvalidExpenseException | ResourceNotFoundException ex) {
            return ToolResult.failure(ex.getMessage());
        } catch (RuntimeException ex) {
            log.warn("Unexpected error in updateBudget tool: type={}", ex.getClass().getSimpleName());
            return ToolResult.failure("Unable to update the budget right now.");
        }
    }

    @Tool(
            name = "getBudgetUtilization",
            description = "Calculates backend-authoritative budget utilization, remaining amount, overrun status, "
                    + "and reached alert thresholds (50%, 75%, 90%, 100%) for the authenticated user."
    )
    public ToolResult<List<BudgetUtilizationResponse>> getBudgetUtilization(
            @ToolParam(required = false, description = "Four-digit calendar year (2000-2100); requires month if provided")
            Integer year,
            @ToolParam(required = false, description = "Calendar month (1-12); requires year if provided")
            Integer month,
            ToolContext toolContext
    ) {
        String userId = AuthenticatedUserContext.requireUserId(toolContext);
        try {
            YearMonth targetMonth = ToolInputParser.parseOptionalYearMonth(year, month);
            List<BudgetUtilizationResponse> utilization = budgetService.getBudgetUtilization(userId, targetMonth);
            return ToolResult.ok("Calculated utilization for " + utilization.size() + " budgets.", utilization);
        } catch (InvalidExpenseException ex) {
            return ToolResult.failure(ex.getMessage());
        } catch (RuntimeException ex) {
            log.warn("Unexpected error in getBudgetUtilization tool: type={}", ex.getClass().getSimpleName());
            return ToolResult.failure("Unable to calculate budget utilization right now.");
        }
    }

    @Tool(
            name = "checkBudgetAlerts",
            description = "Evaluates budget utilization thresholds (50%, 75%, 90%, 100%) for the authenticated user, "
                    + "records newly crossed threshold events once per budget period, and returns newly triggered and active alerts."
    )
    public ToolResult<BudgetAlertsCheckResponse> checkBudgetAlerts(
            @ToolParam(required = false, description = "Four-digit calendar year (2000-2100); requires month if provided")
            Integer year,
            @ToolParam(required = false, description = "Calendar month (1-12); requires year if provided")
            Integer month,
            ToolContext toolContext
    ) {
        String userId = AuthenticatedUserContext.requireUserId(toolContext);
        try {
            YearMonth targetMonth = ToolInputParser.parseOptionalYearMonth(year, month);
            BudgetAlertsCheckResponse alerts = budgetService.checkBudgetAlerts(userId, targetMonth);
            return ToolResult.ok(
                    "Found " + alerts.newlyTriggeredAlerts().size() + " new alert(s) and "
                            + alerts.activeAlerts().size() + " active alert(s).",
                    alerts
            );
        } catch (InvalidExpenseException ex) {
            return ToolResult.failure(ex.getMessage());
        } catch (RuntimeException ex) {
            log.warn("Unexpected error in checkBudgetAlerts tool: type={}", ex.getClass().getSimpleName());
            return ToolResult.failure("Unable to check budget alerts right now.");
        }
    }
}
