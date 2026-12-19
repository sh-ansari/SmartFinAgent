package com.smartfinagent.dto;

import com.smartfinagent.entity.Budget;
import com.smartfinagent.entity.ExpenseCategory;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record BudgetResponse(
        UUID id,
        ExpenseCategory category,
        String scope,
        BigDecimal monthlyLimit,
        String currency,
        int year,
        int month,
        Instant createdAt,
        Instant updatedAt
) {
    public static BudgetResponse from(Budget budget) {
        return new BudgetResponse(
                budget.getId(),
                budget.getCategory(),
                budget.getScopeKey(),
                budget.getMonthlyLimit(),
                budget.getCurrency(),
                budget.getYearMonth().getYear(),
                budget.getYearMonth().getMonthValue(),
                budget.getCreatedAt(),
                budget.getUpdatedAt()
        );
    }
}
