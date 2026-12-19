package com.smartfinagent.ai.tools;

import com.smartfinagent.entity.ExpenseCategory;
import com.smartfinagent.exception.InvalidExpenseException;
import com.smartfinagent.util.MoneyConstants;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

final class ToolInputParser {

    private static final String VALID_CATEGORIES = Arrays.stream(ExpenseCategory.values())
            .map(Enum::name)
            .collect(Collectors.joining(", "));
    private static final int MIN_YEAR = 2000;
    private static final int MAX_YEAR = 2100;

    private ToolInputParser() {
    }

    static ExpenseCategory parseRequiredCategory(String rawCategory) {
        String normalized = MoneyConstants.normalizeOptionalText(rawCategory);
        if (normalized == null) {
            throw new InvalidExpenseException("Category is required. Valid values: " + VALID_CATEGORIES);
        }
        return parseCategoryValue(normalized);
    }

    static ExpenseCategory parseOptionalCategory(String rawCategory) {
        String normalized = MoneyConstants.normalizeOptionalText(rawCategory);
        if (normalized == null) {
            return null;
        }
        return parseCategoryValue(normalized);
    }

    static LocalDate parseOptionalDate(String rawDate, String fieldName) {
        String normalized = MoneyConstants.normalizeOptionalText(rawDate);
        if (normalized == null) {
            return null;
        }
        try {
            return LocalDate.parse(normalized);
        } catch (DateTimeParseException ex) {
            throw new InvalidExpenseException(fieldName + " must be a valid ISO date (yyyy-MM-dd)");
        }
    }

    static YearMonth parseOptionalYearMonth(Integer year, Integer month) {
        if (year == null && month == null) {
            return null;
        }
        if (year == null || month == null) {
            throw new InvalidExpenseException("Both year and month must be provided together");
        }
        if (year < MIN_YEAR || year > MAX_YEAR) {
            throw new InvalidExpenseException("year must be between " + MIN_YEAR + " and " + MAX_YEAR);
        }
        if (month < 1 || month > 12) {
            throw new InvalidExpenseException("month must be between 1 and 12");
        }
        return YearMonth.of(year, month);
    }

    static UUID parseRequiredUuid(String rawId, String fieldName) {
        String normalized = MoneyConstants.normalizeOptionalText(rawId);
        if (normalized == null) {
            throw new InvalidExpenseException(fieldName + " is required");
        }
        try {
            return UUID.fromString(normalized);
        } catch (IllegalArgumentException ex) {
            throw new InvalidExpenseException(fieldName + " must be a valid UUID");
        }
    }

    private static ExpenseCategory parseCategoryValue(String normalized) {
        try {
            return ExpenseCategory.valueOf(normalized.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new InvalidExpenseException(
                    "Invalid category '" + normalized + "'. Valid values: " + VALID_CATEGORIES);
        }
    }
}
