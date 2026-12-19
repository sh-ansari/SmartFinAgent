package com.smartfinagent.dto;

import com.smartfinagent.entity.ExpenseCategory;
import com.smartfinagent.util.MoneyConstants;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record UpdateExpenseRequest(
        @NotNull(message = "Amount is required")
        @DecimalMin(value = MoneyConstants.MIN_AMOUNT_STR, message = "Amount must be at least 0.01")
        @DecimalMax(value = MoneyConstants.MAX_AMOUNT_STR, message = "Amount exceeds maximum allowed value")
        @Digits(integer = 12, fraction = 2, message = "Amount must have at most 12 integer digits and 2 decimals")
        BigDecimal amount,

        @Pattern(regexp = "^[A-Z]{3}$", message = "Currency must be a 3-letter uppercase ISO code")
        String currency,

        @Size(max = 150, message = "Merchant must not exceed 150 characters")
        String merchant,

        @Size(max = 500, message = "Description must not exceed 500 characters")
        String description,

        @NotNull(message = "Category is required")
        ExpenseCategory category,

        @NotNull(message = "Expense date is required")
        LocalDate expenseDate
) {
}
