package com.smartfinagent.dto;

import com.smartfinagent.entity.Expense;
import com.smartfinagent.entity.ExpenseCategory;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record ExpenseResponse(
        UUID id,
        BigDecimal amount,
        String currency,
        String merchant,
        String description,
        ExpenseCategory category,
        LocalDate expenseDate,
        Instant createdAt,
        Instant updatedAt
) {
    public static ExpenseResponse from(Expense expense) {
        return new ExpenseResponse(
                expense.getId(),
                expense.getAmount(),
                expense.getCurrency(),
                expense.getMerchant(),
                expense.getDescription(),
                expense.getCategory(),
                expense.getExpenseDate(),
                expense.getCreatedAt(),
                expense.getUpdatedAt()
        );
    }
}
