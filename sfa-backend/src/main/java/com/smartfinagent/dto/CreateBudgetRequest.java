package com.smartfinagent.dto;

import com.smartfinagent.entity.ExpenseCategory;
import com.smartfinagent.util.MoneyConstants;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.time.YearMonth;

public record CreateBudgetRequest(
        ExpenseCategory category,

        @NotNull(message = "Monthly limit is required")
        @DecimalMin(value = MoneyConstants.MIN_AMOUNT_STR, message = "Monthly limit must be at least 0.01")
        @DecimalMax(value = MoneyConstants.MAX_AMOUNT_STR, message = "Monthly limit exceeds maximum allowed value")
        @Digits(integer = 12, fraction = 2, message = "Monthly limit must have at most 12 integer digits and 2 decimals")
        BigDecimal monthlyLimit,

        @Pattern(regexp = "^[A-Z]{3}$", message = "Currency must be a 3-letter uppercase ISO code")
        String currency,

        YearMonth budgetMonth
) {
}
