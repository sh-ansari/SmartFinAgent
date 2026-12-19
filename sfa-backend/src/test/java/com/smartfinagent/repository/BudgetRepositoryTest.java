package com.smartfinagent.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.smartfinagent.entity.Budget;
import com.smartfinagent.entity.BudgetAlertEvent;
import com.smartfinagent.entity.ExpenseCategory;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class BudgetRepositoryTest {

    private static final String USER_A = "budget-user-a";
    private static final String USER_B = "budget-user-b";
    private static final YearMonth DEC_2026 = YearMonth.of(2026, 12);

    @Autowired
    private BudgetRepository budgetRepository;

    @Autowired
    private BudgetAlertEventRepository alertEventRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void enforcesUniqueConstraintForBothCategoryAndOverallNullCategoryBudgets() {
        budgetRepository.saveAndFlush(new Budget(USER_A, ExpenseCategory.FOOD, new BigDecimal("8000"), "inr", DEC_2026));
        budgetRepository.saveAndFlush(new Budget(USER_A, null, new BigDecimal("25000"), "INR", DEC_2026));
        // Same scope & month for a different user is allowed
        budgetRepository.saveAndFlush(new Budget(USER_B, null, new BigDecimal("30000"), "INR", DEC_2026));

        entityManager.clear();

        List<Budget> userABudgets = budgetRepository.findByUserIdAndBudgetMonthOrderByScopeKeyAsc(
                USER_A, LocalDate.of(2026, 12, 1));
        assertThat(userABudgets)
                .extracting(Budget::getScopeKey)
                .containsExactly("FOOD", "OVERALL");

        // Duplicate OVERALL (null category) budget for same user/month must fail at DB constraint level
        assertThatThrownBy(() -> {
            budgetRepository.saveAndFlush(new Budget(USER_A, null, new BigDecimal("10000"), "INR", DEC_2026));
        }).isInstanceOfAny(DataIntegrityViolationException.class, jakarta.persistence.PersistenceException.class);
    }

    @Test
    void enforcesUniqueAlertEventPerBudgetMonthAndThresholdAndSupportsLargePercentages() {
        Budget budget = budgetRepository.saveAndFlush(
                new Budget(USER_A, ExpenseCategory.FOOD, new BigDecimal("0.01"), "INR", DEC_2026));
        LocalDate normalizedMonth = LocalDate.of(2026, 12, 1);

        BudgetAlertEvent event = alertEventRepository.saveAndFlush(new BudgetAlertEvent(
                budget.getId(),
                USER_A,
                normalizedMonth,
                100,
                new BigDecimal("100000.00"),
                new BigDecimal("10.00"),
                new BigDecimal("0.01"),
                "INR",
                Instant.now()
        ));
        assertThat(event.getId()).isNotNull();

        // Duplicate (budget_id, budget_month, threshold_percent) must fail at DB constraint level
        assertThatThrownBy(() -> {
            alertEventRepository.saveAndFlush(new BudgetAlertEvent(
                    budget.getId(),
                    USER_A,
                    normalizedMonth,
                    100,
                    new BigDecimal("150000.00"),
                    new BigDecimal("15.00"),
                    new BigDecimal("0.01"),
                    "INR",
                    Instant.now()
            ));
        }).isInstanceOfAny(DataIntegrityViolationException.class, jakarta.persistence.PersistenceException.class);
    }

    @Test
    void deleteByBudgetIdAndUserId_removesOnlyMatchingUserAlerts() {
        Budget budgetA = budgetRepository.saveAndFlush(
                new Budget(USER_A, ExpenseCategory.FOOD, new BigDecimal("5000"), "INR", DEC_2026));
        Budget budgetB = budgetRepository.saveAndFlush(
                new Budget(USER_B, ExpenseCategory.FOOD, new BigDecimal("5000"), "INR", DEC_2026));
        LocalDate month = LocalDate.of(2026, 12, 1);

        alertEventRepository.saveAndFlush(new BudgetAlertEvent(
                budgetA.getId(), USER_A, month, 50,
                new BigDecimal("50.00"), new BigDecimal("2500.00"), new BigDecimal("5000.00"), "INR", Instant.now()));
        alertEventRepository.saveAndFlush(new BudgetAlertEvent(
                budgetB.getId(), USER_B, month, 50,
                new BigDecimal("50.00"), new BigDecimal("2500.00"), new BigDecimal("5000.00"), "INR", Instant.now()));

        alertEventRepository.deleteByBudgetIdAndUserId(budgetA.getId(), USER_B); // wrong user -> no-op
        alertEventRepository.flush();
        assertThat(alertEventRepository.findByBudgetIdAndUserIdOrderByThresholdPercentAsc(budgetA.getId(), USER_A))
                .hasSize(1);

        alertEventRepository.deleteByBudgetIdAndUserId(budgetA.getId(), USER_A);
        alertEventRepository.flush();
        assertThat(alertEventRepository.findByBudgetIdAndUserIdOrderByThresholdPercentAsc(budgetA.getId(), USER_A))
                .isEmpty();
        assertThat(alertEventRepository.findByBudgetIdAndUserIdOrderByThresholdPercentAsc(budgetB.getId(), USER_B))
                .hasSize(1);
    }
}
