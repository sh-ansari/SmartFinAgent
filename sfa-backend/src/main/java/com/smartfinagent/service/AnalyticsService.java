package com.smartfinagent.service;

import com.smartfinagent.dto.CategoryTotalResponse;
import com.smartfinagent.dto.MonthlySummaryResponse;
import com.smartfinagent.dto.TopCategoriesResponse;
import com.smartfinagent.entity.Expense;
import com.smartfinagent.entity.ExpenseCategory;
import com.smartfinagent.exception.InvalidExpenseException;
import com.smartfinagent.repository.ExpenseRepository;
import com.smartfinagent.util.MoneyConstants;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnalyticsService {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(MoneyConstants.MONEY_SCALE, RoundingMode.HALF_UP);
    private static final int DEFAULT_TOP_CATEGORIES_LIMIT = 3;
    private static final int MAX_TOP_CATEGORIES_LIMIT = ExpenseCategory.values().length;

    private final ExpenseRepository expenseRepository;
    private final Clock clock;

    public AnalyticsService(ExpenseRepository expenseRepository, Clock clock) {
        this.expenseRepository = expenseRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public MonthlySummaryResponse getMonthlySummary(String userId, YearMonth targetMonth, String currency) {
        String scopedUser = requireUserId(userId);
        YearMonth month = targetMonth != null ? targetMonth : YearMonth.now(clock);
        String targetCurrency = validateCurrency(currency);

        LocalDate startDate = month.atDay(1);
        LocalDate endDate = month.atEndOfMonth();

        List<Expense> monthExpenses = expenseRepository
                .findByUserIdAndExpenseDateBetweenOrderByExpenseDateDescCreatedAtDesc(scopedUser, startDate, endDate);

        MonthAggregation aggregation = aggregate(monthExpenses, targetCurrency);

        return new MonthlySummaryResponse(
                month.getYear(),
                month.getMonthValue(),
                startDate,
                endDate,
                targetCurrency,
                aggregation.totalSpent(),
                aggregation.transactionCount(),
                aggregation.averageExpense(),
                aggregation.largestExpense(),
                aggregation.categoryTotals(),
                aggregation.excludedOtherCurrencyCount()
        );
    }

    @Transactional(readOnly = true)
    public TopCategoriesResponse getTopCategories(String userId, YearMonth targetMonth, String currency, Integer limit) {
        int effectiveLimit = validateTopCategoriesLimit(limit);
        MonthlySummaryResponse summary = getMonthlySummary(userId, targetMonth, currency);

        List<CategoryTotalResponse> topCategories = summary.categoryTotals().stream()
                .limit(effectiveLimit)
                .toList();

        return new TopCategoriesResponse(
                summary.year(),
                summary.month(),
                summary.currency(),
                summary.totalSpent(),
                effectiveLimit,
                topCategories,
                summary.excludedOtherCurrencyCount()
        );
    }

    private MonthAggregation aggregate(List<Expense> expenses, String targetCurrency) {
        BigDecimal total = ZERO_MONEY;
        BigDecimal largest = null;
        int count = 0;
        int excludedOtherCurrency = 0;
        Map<ExpenseCategory, CategoryAccumulator> buckets = new EnumMap<>(ExpenseCategory.class);

        for (Expense expense : expenses) {
            if (!targetCurrency.equals(expense.getCurrency())) {
                excludedOtherCurrency++;
                continue;
            }
            BigDecimal amount = MoneyConstants.normalizeAmount(expense.getAmount());
            total = total.add(amount);
            count++;
            if (largest == null || amount.compareTo(largest) > 0) {
                largest = amount;
            }
            buckets.computeIfAbsent(expense.getCategory(), ignored -> new CategoryAccumulator())
                    .add(amount);
        }

        BigDecimal average = count > 0
                ? total.divide(BigDecimal.valueOf(count), MoneyConstants.MONEY_SCALE, MoneyConstants.DEFAULT_ROUNDING_MODE)
                : ZERO_MONEY;

        BigDecimal finalTotal = total;
        List<CategoryTotalResponse> categoryTotals = buckets.entrySet().stream()
                .map(entry -> new CategoryTotalResponse(
                        entry.getKey(),
                        entry.getValue().total,
                        entry.getValue().count,
                        computePercentage(entry.getValue().total, finalTotal)
                ))
                .sorted(Comparator
                        .comparing(CategoryTotalResponse::totalAmount).reversed()
                        .thenComparing(c -> c.category().name()))
                .toList();

        return new MonthAggregation(
                MoneyConstants.normalizeAmount(total),
                count,
                average,
                largest,
                categoryTotals,
                excludedOtherCurrency
        );
    }

    private BigDecimal computePercentage(BigDecimal part, BigDecimal total) {
        if (total.compareTo(BigDecimal.ZERO) <= 0) {
            return ZERO_MONEY;
        }
        return part.multiply(ONE_HUNDRED)
                .divide(total, MoneyConstants.MONEY_SCALE, MoneyConstants.DEFAULT_ROUNDING_MODE);
    }

    private int validateTopCategoriesLimit(Integer limit) {
        if (limit == null) {
            return DEFAULT_TOP_CATEGORIES_LIMIT;
        }
        if (limit < 1 || limit > MAX_TOP_CATEGORIES_LIMIT) {
            throw new InvalidExpenseException("limit must be between 1 and " + MAX_TOP_CATEGORIES_LIMIT);
        }
        return limit;
    }

    private String requireUserId(String userId) {
        String trimmed = MoneyConstants.normalizeOptionalText(userId);
        if (trimmed == null) {
            throw new InvalidExpenseException("User scope is required");
        }
        return trimmed;
    }

    private String validateCurrency(String rawCurrency) {
        String normalized = MoneyConstants.normalizeCurrency(rawCurrency);
        if (!normalized.matches("^[A-Z]{3}$")) {
            throw new InvalidExpenseException("Currency must be a 3-letter uppercase ISO code");
        }
        return normalized;
    }

    private static final class CategoryAccumulator {
        private BigDecimal total = ZERO_MONEY;
        private int count = 0;

        private void add(BigDecimal amount) {
            this.total = this.total.add(amount);
            this.count++;
        }
    }

    private record MonthAggregation(
            BigDecimal totalSpent,
            int transactionCount,
            BigDecimal averageExpense,
            BigDecimal largestExpense,
            List<CategoryTotalResponse> categoryTotals,
            int excludedOtherCurrencyCount
    ) {
    }
}
