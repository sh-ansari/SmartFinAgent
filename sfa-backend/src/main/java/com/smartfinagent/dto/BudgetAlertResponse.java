package com.smartfinagent.dto;

import com.smartfinagent.entity.BudgetAlertEvent;
import com.smartfinagent.entity.ExpenseCategory;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.UUID;

public record BudgetAlertResponse(
        UUID alertId,
        UUID budgetId,
        ExpenseCategory category,
        String scope,
        int year,
        int month,
        int thresholdPercent,
        BigDecimal utilizationPercent,
        BigDecimal spentAmount,
        BigDecimal limitAmount,
        String currency,
        Instant triggeredAt
) {
    public static BudgetAlertResponse from(BudgetAlertEvent event, ExpenseCategory category, String scope) {
        YearMonth ym = YearMonth.from(event.getBudgetMonth());
        return new BudgetAlertResponse(
                event.getId(),
                event.getBudgetId(),
                category,
                scope,
                ym.getYear(),
                ym.getMonthValue(),
                event.getThresholdPercent(),
                event.getUtilizationPercent(),
                event.getSpentAmount(),
                event.getLimitAmount(),
                event.getCurrency(),
                event.getTriggeredAt()
        );
    }
}
