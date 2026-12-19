package com.smartfinagent.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record MonthlySummaryResponse(
        int year,
        int month,
        LocalDate startDate,
        LocalDate endDate,
        String currency,
        BigDecimal totalSpent,
        int transactionCount,
        BigDecimal averageExpense,
        BigDecimal largestExpense,
        List<CategoryTotalResponse> categoryTotals,
        int excludedOtherCurrencyCount
) {
}
