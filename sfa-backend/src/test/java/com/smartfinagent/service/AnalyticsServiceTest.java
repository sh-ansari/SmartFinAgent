package com.smartfinagent.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartfinagent.dto.CategoryTotalResponse;
import com.smartfinagent.dto.MonthlySummaryResponse;
import com.smartfinagent.dto.TopCategoriesResponse;
import com.smartfinagent.entity.Expense;
import com.smartfinagent.entity.ExpenseCategory;
import com.smartfinagent.exception.InvalidExpenseException;
import com.smartfinagent.repository.ExpenseRepository;
import com.smartfinagent.util.MoneyConstants;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceTest {

    private static final String USER_ID = "user-123";
    // 2026-11-30T20:00:00Z -> 2026-12-01T01:30:00+05:30 in Asia/Kolkata
    private static final Instant FIXED_INSTANT = Instant.parse("2026-11-30T20:00:00Z");

    @Mock
    private ExpenseRepository expenseRepository;

    private AnalyticsService analyticsService;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(FIXED_INSTANT, MoneyConstants.DEFAULT_ZONE_ID);
        analyticsService = new AnalyticsService(expenseRepository, fixedClock);
    }

    @Test
    void getMonthlySummary_defaultsToCurrentMonthInAsiaKolkata() {
        LocalDate start = LocalDate.of(2026, 12, 1);
        LocalDate end = LocalDate.of(2026, 12, 31);
        when(expenseRepository.findByUserIdAndExpenseDateBetweenOrderByExpenseDateDescCreatedAtDesc(
                USER_ID, start, end))
                .thenReturn(List.of());

        MonthlySummaryResponse summary = analyticsService.getMonthlySummary(USER_ID, null, null);

        assertThat(summary.year()).isEqualTo(2026);
        assertThat(summary.month()).isEqualTo(12);
        assertThat(summary.startDate()).isEqualTo(start);
        assertThat(summary.endDate()).isEqualTo(end);
        assertThat(summary.currency()).isEqualTo("INR");
        assertThat(summary.totalSpent()).isEqualByComparingTo("0.00");
        assertThat(summary.transactionCount()).isZero();
        assertThat(summary.averageExpense()).isEqualByComparingTo("0.00");
        assertThat(summary.largestExpense()).isNull();
        assertThat(summary.categoryTotals()).isEmpty();
        assertThat(summary.excludedOtherCurrencyCount()).isZero();
    }

    @Test
    void getMonthlySummary_calculatesAuthoritativeBigDecimalMetricsAndExcludesOtherCurrencies() {
        YearMonth month = YearMonth.of(2024, 2); // leap year!
        LocalDate start = LocalDate.of(2024, 2, 1);
        LocalDate end = LocalDate.of(2024, 2, 29);

        List<Expense> expenses = List.of(
                expense("500.00", "INR", ExpenseCategory.FOOD, LocalDate.of(2024, 2, 10)),
                expense("1500.00", "INR", ExpenseCategory.UTILITIES, LocalDate.of(2024, 2, 29)),
                expense("1000.00", "INR", ExpenseCategory.FOOD, LocalDate.of(2024, 2, 15)),
                expense("20.00", "USD", ExpenseCategory.SUBSCRIPTIONS, LocalDate.of(2024, 2, 20))
        );
        when(expenseRepository.findByUserIdAndExpenseDateBetweenOrderByExpenseDateDescCreatedAtDesc(
                USER_ID, start, end))
                .thenReturn(expenses);

        MonthlySummaryResponse summary = analyticsService.getMonthlySummary(USER_ID, month, "INR");

        verify(expenseRepository).findByUserIdAndExpenseDateBetweenOrderByExpenseDateDescCreatedAtDesc(
                USER_ID, start, end);

        assertThat(summary.totalSpent()).isEqualByComparingTo("3000.00");
        assertThat(summary.totalSpent().scale()).isEqualTo(2);
        assertThat(summary.transactionCount()).isEqualTo(3);
        assertThat(summary.averageExpense()).isEqualByComparingTo("1000.00");
        assertThat(summary.largestExpense()).isEqualByComparingTo("1500.00");
        assertThat(summary.excludedOtherCurrencyCount()).isEqualTo(1);

        // Tie between FOOD (1500) and UTILITIES (1500) breaks alphabetically: FOOD then UTILITIES
        assertThat(summary.categoryTotals()).hasSize(2);
        assertThat(summary.categoryTotals().get(0))
                .extracting(CategoryTotalResponse::category, CategoryTotalResponse::totalAmount,
                        CategoryTotalResponse::transactionCount, CategoryTotalResponse::percentage)
                .containsExactly(ExpenseCategory.FOOD, new BigDecimal("1500.00"), 2, new BigDecimal("50.00"));
        assertThat(summary.categoryTotals().get(1))
                .extracting(CategoryTotalResponse::category, CategoryTotalResponse::totalAmount,
                        CategoryTotalResponse::transactionCount, CategoryTotalResponse::percentage)
                .containsExactly(ExpenseCategory.UTILITIES, new BigDecimal("1500.00"), 1, new BigDecimal("50.00"));
    }

    @Test
    void getTopCategories_limitsResultsAndUsesDefaultLimitThree() {
        YearMonth month = YearMonth.of(2026, 12);
        List<Expense> expenses = List.of(
                expense("8000.00", "INR", ExpenseCategory.RENT, LocalDate.of(2026, 12, 1)),
                expense("2000.00", "INR", ExpenseCategory.FOOD, LocalDate.of(2026, 12, 2)),
                expense("1500.00", "INR", ExpenseCategory.UTILITIES, LocalDate.of(2026, 12, 3)),
                expense("500.00", "INR", ExpenseCategory.TRANSPORT, LocalDate.of(2026, 12, 4))
        );
        when(expenseRepository.findByUserIdAndExpenseDateBetweenOrderByExpenseDateDescCreatedAtDesc(
                USER_ID, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)))
                .thenReturn(expenses);

        TopCategoriesResponse top3 = analyticsService.getTopCategories(USER_ID, month, "INR", null);
        assertThat(top3.limit()).isEqualTo(3);
        assertThat(top3.totalSpent()).isEqualByComparingTo("12000.00");
        assertThat(top3.categories())
                .extracting(CategoryTotalResponse::category)
                .containsExactly(ExpenseCategory.RENT, ExpenseCategory.FOOD, ExpenseCategory.UTILITIES);
        assertThat(top3.categories().get(0).percentage()).isEqualByComparingTo("66.67");

        TopCategoriesResponse top1 = analyticsService.getTopCategories(USER_ID, month, "INR", 1);
        assertThat(top1.categories()).hasSize(1);
        assertThat(top1.categories().get(0).category()).isEqualTo(ExpenseCategory.RENT);
    }

    @Test
    void rejectsBlankUserIdInvalidCurrencyAndInvalidLimit() {
        assertThatThrownBy(() -> analyticsService.getMonthlySummary("  ", YearMonth.of(2026, 12), "INR"))
                .isInstanceOf(InvalidExpenseException.class)
                .hasMessageContaining("User scope");

        assertThatThrownBy(() -> analyticsService.getMonthlySummary(USER_ID, YearMonth.of(2026, 12), "RUPEE"))
                .isInstanceOf(InvalidExpenseException.class)
                .hasMessageContaining("3-letter uppercase ISO code");

        assertThatThrownBy(() -> analyticsService.getTopCategories(USER_ID, YearMonth.of(2026, 12), "INR", 0))
                .isInstanceOf(InvalidExpenseException.class)
                .hasMessageContaining("limit");

        assertThatThrownBy(() -> analyticsService.getTopCategories(USER_ID, YearMonth.of(2026, 12), "INR", 15))
                .isInstanceOf(InvalidExpenseException.class)
                .hasMessageContaining("limit");
    }

    private Expense expense(String amount, String currency, ExpenseCategory category, LocalDate date) {
        return new Expense(USER_ID, new BigDecimal(amount), currency, "Merchant", null, category, date);
    }
}
