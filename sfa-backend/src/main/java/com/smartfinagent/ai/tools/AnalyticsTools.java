package com.smartfinagent.ai.tools;

import com.smartfinagent.dto.MonthlySummaryResponse;
import com.smartfinagent.dto.TopCategoriesResponse;
import com.smartfinagent.exception.InvalidExpenseException;
import com.smartfinagent.service.AnalyticsService;
import java.time.YearMonth;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class AnalyticsTools {

    private static final Logger log = LoggerFactory.getLogger(AnalyticsTools.class);

    private final AnalyticsService analyticsService;

    public AnalyticsTools(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @Tool(
            name = "getMonthlySummary",
            description = "Returns the backend-calculated monthly spending summary for the authenticated user, "
                    + "including total spent, transaction count, average, largest expense, and category breakdown."
    )
    public ToolResult<MonthlySummaryResponse> getMonthlySummary(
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
            YearMonth targetMonth = ToolInputParser.parseOptionalYearMonth(year, month);
            MonthlySummaryResponse summary = analyticsService.getMonthlySummary(userId, targetMonth, currency);
            return ToolResult.ok("Monthly summary calculated successfully.", summary);
        } catch (InvalidExpenseException ex) {
            return ToolResult.failure(ex.getMessage());
        } catch (RuntimeException ex) {
            log.warn("Unexpected error in getMonthlySummary tool: type={}", ex.getClass().getSimpleName());
            return ToolResult.failure("Unable to calculate the monthly summary right now.");
        }
    }

    @Tool(
            name = "getTopCategories",
            description = "Returns the top spending categories for the authenticated user for a given month "
                    + "(defaults to the current month in Asia/Kolkata), ranked by backend-calculated total amount."
    )
    public ToolResult<TopCategoriesResponse> getTopCategories(
            @ToolParam(required = false, description = "Four-digit calendar year (2000-2100); requires month if provided")
            Integer year,
            @ToolParam(required = false, description = "Calendar month (1-12); requires year if provided")
            Integer month,
            @ToolParam(required = false, description = "3-letter uppercase ISO currency code; defaults to INR")
            String currency,
            @ToolParam(required = false, description = "Number of top categories to return (default 3)")
            Integer limit,
            ToolContext toolContext
    ) {
        String userId = AuthenticatedUserContext.requireUserId(toolContext);
        try {
            YearMonth targetMonth = ToolInputParser.parseOptionalYearMonth(year, month);
            TopCategoriesResponse topCategories = analyticsService.getTopCategories(userId, targetMonth, currency, limit);
            return ToolResult.ok("Top categories calculated successfully.", topCategories);
        } catch (InvalidExpenseException ex) {
            return ToolResult.failure(ex.getMessage());
        } catch (RuntimeException ex) {
            log.warn("Unexpected error in getTopCategories tool: type={}", ex.getClass().getSimpleName());
            return ToolResult.failure("Unable to calculate top categories right now.");
        }
    }
}
