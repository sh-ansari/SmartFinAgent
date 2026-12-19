package com.smartfinagent.dto;

import java.math.BigDecimal;
import java.util.List;

public record TopCategoriesResponse(
        int year,
        int month,
        String currency,
        BigDecimal totalSpent,
        int limit,
        List<CategoryTotalResponse> categories,
        int excludedOtherCurrencyCount
) {
}
