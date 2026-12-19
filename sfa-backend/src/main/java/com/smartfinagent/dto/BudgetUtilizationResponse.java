package com.smartfinagent.dto;

import com.smartfinagent.entity.ExpenseCategory;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record BudgetUtilizationResponse(
        UUID budgetId,
        ExpenseCategory category,
        String scope,
        int year,
        int month,
        String currency,
        BigDecimal monthlyLimit,
        BigDecimal spentAmount,
        BigDecimal remainingAmount,
        BigDecimal overrunAmount,
        BigDecimal utilizationPercent,
        boolean overBudget,
        Integer highestReachedThreshold,
        List<Integer> reachedThresholds,
        int excludedOtherCurrencyCount
) {
}
