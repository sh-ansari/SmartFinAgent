package com.smartfinagent.ai.tools;

import com.smartfinagent.dto.ConfirmationChallengeResponse;
import com.smartfinagent.dto.ConfirmationSummaryResponse;
import com.smartfinagent.dto.CreateExpenseRequest;
import com.smartfinagent.dto.ExpenseResponse;
import com.smartfinagent.entity.ExpenseCategory;
import com.smartfinagent.exception.InvalidExpenseException;
import com.smartfinagent.exception.ResourceNotFoundException;
import com.smartfinagent.service.ConfirmationService;
import com.smartfinagent.service.ExpenseService;
import com.smartfinagent.util.MoneyConstants;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class ExpenseTools {

    private static final Logger log = LoggerFactory.getLogger(ExpenseTools.class);
    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 50;
    private static final int MAX_MERCHANT_LENGTH = 150;
    private static final int MAX_DESCRIPTION_LENGTH = 500;

    private final ExpenseService expenseService;
    private final ConfirmationService confirmationService;

    public ExpenseTools(ExpenseService expenseService, ConfirmationService confirmationService) {
        this.expenseService = expenseService;
        this.confirmationService = confirmationService;
    }

    @Tool(
            name = "addExpense",
            description = "Records a new expense for the authenticated user. "
                    + "Amount, category, merchant, description, date, and currency are validated by the backend."
    )
    public ToolResult<ExpenseResponse> addExpense(
            @ToolParam(description = "Positive expense amount with at most 2 decimal places (e.g. 500 or 249.50)")
            BigDecimal amount,
            @ToolParam(description = "Expense category: FOOD, GROCERIES, TRANSPORT, UTILITIES, RENT, HEALTHCARE, "
                    + "ENTERTAINMENT, SHOPPING, EDUCATION, TRAVEL, SUBSCRIPTIONS, PERSONAL_CARE, INVESTMENTS, or OTHER")
            String category,
            @ToolParam(required = false, description = "Merchant or payee name (max 150 characters)")
            String merchant,
            @ToolParam(required = false, description = "Optional short note or description (max 500 characters)")
            String description,
            @ToolParam(required = false, description = "Expense date in ISO format yyyy-MM-dd; defaults to today in Asia/Kolkata")
            String expenseDate,
            @ToolParam(required = false, description = "3-letter uppercase ISO currency code; defaults to INR")
            String currency,
            ToolContext toolContext
    ) {
        String userId = AuthenticatedUserContext.requireUserId(toolContext);
        try {
            ExpenseCategory parsedCategory = ToolInputParser.parseRequiredCategory(category);
            LocalDate parsedDate = ToolInputParser.parseOptionalDate(expenseDate, "expenseDate");
            validateMaxLength(merchant, MAX_MERCHANT_LENGTH, "merchant");
            validateMaxLength(description, MAX_DESCRIPTION_LENGTH, "description");
            String normalizedCurrency = currency != null && !currency.isBlank()
                    ? MoneyConstants.normalizeCurrency(currency)
                    : null;

            CreateExpenseRequest request = new CreateExpenseRequest(
                    amount,
                    normalizedCurrency,
                    merchant,
                    description,
                    parsedCategory,
                    parsedDate
            );
            ExpenseResponse created = expenseService.createExpense(userId, request);
            return ToolResult.ok("Expense recorded successfully.", created);
        } catch (InvalidExpenseException ex) {
            return ToolResult.failure(ex.getMessage());
        } catch (RuntimeException ex) {
            log.warn("Unexpected error in addExpense tool: type={}", ex.getClass().getSimpleName());
            return ToolResult.failure("Unable to record the expense right now.");
        }
    }

    @Tool(
            name = "getExpenses",
            description = "Retrieves expenses for the authenticated user with optional inclusive date range, "
                    + "category, merchant substring, and result limit (1-50, default 20)."
    )
    public ToolResult<ExpenseListToolData> getExpenses(
            @ToolParam(required = false, description = "Inclusive start date in ISO format yyyy-MM-dd (requires endDate)")
            String startDate,
            @ToolParam(required = false, description = "Inclusive end date in ISO format yyyy-MM-dd (requires startDate)")
            String endDate,
            @ToolParam(required = false, description = "Optional category filter matching a valid ExpenseCategory")
            String category,
            @ToolParam(required = false, description = "Optional case-insensitive merchant name filter")
            String merchant,
            @ToolParam(required = false, description = "Maximum number of expenses to return (1-50, default 20)")
            Integer limit,
            ToolContext toolContext
    ) {
        String userId = AuthenticatedUserContext.requireUserId(toolContext);
        try {
            LocalDate parsedStart = ToolInputParser.parseOptionalDate(startDate, "startDate");
            LocalDate parsedEnd = ToolInputParser.parseOptionalDate(endDate, "endDate");
            ExpenseCategory parsedCategory = ToolInputParser.parseOptionalCategory(category);
            int effectiveLimit = validateLimit(limit);

            List<ExpenseResponse> matched = expenseService.getExpenses(
                    userId, parsedStart, parsedEnd, parsedCategory, merchant
            );
            List<ExpenseResponse> limited = matched.stream().limit(effectiveLimit).toList();
            boolean truncated = matched.size() > limited.size();

            ExpenseListToolData data = new ExpenseListToolData(
                    matched.size(),
                    limited.size(),
                    truncated,
                    limited
            );
            return ToolResult.ok("Retrieved " + limited.size() + " of " + matched.size() + " matching expenses.", data);
        } catch (InvalidExpenseException ex) {
            return ToolResult.failure(ex.getMessage());
        } catch (RuntimeException ex) {
            log.warn("Unexpected error in getExpenses tool: type={}", ex.getClass().getSimpleName());
            return ToolResult.failure("Unable to retrieve expenses right now.");
        }
    }

    @Tool(
            name = "requestExpenseDeletion",
            description = "Stages a pending deletion confirmation for a specific expense owned by the authenticated user. "
                    + "Does NOT delete the expense. The user must explicitly confirm the deletion outside chat."
    )
    public ToolResult<ConfirmationSummaryResponse> requestExpenseDeletion(
            @ToolParam(description = "UUID of the expense to stage for deletion")
            String expenseId,
            ToolContext toolContext
    ) {
        String userId = AuthenticatedUserContext.requireUserId(toolContext);
        try {
            UUID parsedId = ToolInputParser.parseRequiredUuid(expenseId, "expenseId");
            ConfirmationChallengeResponse challenge = confirmationService.requestExpenseDeletion(userId, parsedId);
            // Never return challenge.confirmationToken() to the LLM so it cannot bypass explicit user confirmation.
            return ToolResult.ok(
                    "Deletion confirmation requested. The expense has NOT been deleted yet; "
                            + "ask the user to confirm in the app confirmation prompt before expiration.",
                    ConfirmationSummaryResponse.from(challenge)
            );
        } catch (InvalidExpenseException | ResourceNotFoundException ex) {
            return ToolResult.failure(ex.getMessage());
        } catch (RuntimeException ex) {
            log.warn("Unexpected error in requestExpenseDeletion tool: type={}", ex.getClass().getSimpleName());
            return ToolResult.failure("Unable to request expense deletion right now.");
        }
    }

    private int validateLimit(Integer limit) {
        if (limit == null) {
            return DEFAULT_LIMIT;
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new InvalidExpenseException("limit must be between 1 and " + MAX_LIMIT);
        }
        return limit;
    }

    private void validateMaxLength(String value, int maxLength, String fieldName) {
        if (value != null && value.trim().length() > maxLength) {
            throw new InvalidExpenseException(fieldName + " must not exceed " + maxLength + " characters");
        }
    }
}
