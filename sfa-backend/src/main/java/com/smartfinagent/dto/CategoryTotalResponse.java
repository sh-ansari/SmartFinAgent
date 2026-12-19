package com.smartfinagent.dto;

import com.smartfinagent.entity.ExpenseCategory;
import java.math.BigDecimal;

public record CategoryTotalResponse(
        ExpenseCategory category,
        BigDecimal totalAmount,
        int transactionCount,
        BigDecimal percentage
) {
}
