package com.smartfinagent.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.smartfinagent.entity.Expense;
import com.smartfinagent.entity.ExpenseCategory;
import com.smartfinagent.util.MoneyConstants;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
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
class ExpenseRepositoryTest {

    private static final String USER_A = "user-a";
    private static final String USER_B = "user-b";

    @Autowired
    private ExpenseRepository expenseRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void saveAndFindByIdAndUserId_persistsNormalizedMoneyAndLifecycleFields() {
        Expense expense = new Expense(
                USER_A,
                new BigDecimal("500"),
                "inr",
                "Swiggy",
                "Dinner order",
                ExpenseCategory.FOOD,
                LocalDate.of(2026, 12, 18)
        );

        Expense saved = expenseRepository.saveAndFlush(expense);
        entityManager.clear();

        Optional<Expense> foundForOwner = expenseRepository.findByIdAndUserId(saved.getId(), USER_A);
        Optional<Expense> foundForOther = expenseRepository.findByIdAndUserId(saved.getId(), USER_B);

        assertThat(foundForOwner).isPresent();
        Expense reloaded = foundForOwner.get();
        assertThat(reloaded.getAmount()).isEqualByComparingTo("500.00");
        assertThat(reloaded.getAmount().scale()).isEqualTo(2);
        assertThat(reloaded.getCurrency()).isEqualTo("INR");
        assertThat(reloaded.getMerchant()).isEqualTo("Swiggy");
        assertThat(reloaded.getDescription()).isEqualTo("Dinner order");
        assertThat(reloaded.getCategory()).isEqualTo(ExpenseCategory.FOOD);
        assertThat(reloaded.getExpenseDate()).isEqualTo(LocalDate.of(2026, 12, 18));
        assertThat(reloaded.getCreatedAt()).isNotNull();
        assertThat(reloaded.getUpdatedAt()).isNotNull();
        assertThat(reloaded.getVersion()).isEqualTo(0L);

        assertThat(foundForOther).isEmpty();
        assertThat(expenseRepository.existsByIdAndUserId(saved.getId(), USER_A)).isTrue();
        assertThat(expenseRepository.existsByIdAndUserId(saved.getId(), USER_B)).isFalse();
    }

    @Test
    void maxAllowedAmount_persistsWithoutPrecisionLoss() {
        Expense expense = new Expense(
                USER_A,
                MoneyConstants.MAX_AMOUNT,
                "INR",
                "Property",
                "High-value payment",
                ExpenseCategory.OTHER,
                LocalDate.of(2026, 12, 19)
        );

        Expense saved = expenseRepository.saveAndFlush(expense);
        entityManager.clear();

        Expense reloaded = expenseRepository.findByIdAndUserId(saved.getId(), USER_A).orElseThrow();
        assertThat(reloaded.getAmount()).isEqualByComparingTo(MoneyConstants.MAX_AMOUNT);
        assertThat(reloaded.getAmount().scale()).isEqualTo(2);
    }

    @Test
    void findByUserId_ordersByExpenseDateDescThenCreatedAtDescAndIsolatesUsers() throws InterruptedException {
        Expense older = expenseRepository.saveAndFlush(new Expense(
                USER_A, new BigDecimal("100.00"), "INR", "Metro", null,
                ExpenseCategory.TRANSPORT, LocalDate.of(2026, 12, 10)));
        Expense sameDayFirst = expenseRepository.saveAndFlush(new Expense(
                USER_A, new BigDecimal("200.00"), "INR", "Cafe", null,
                ExpenseCategory.FOOD, LocalDate.of(2026, 12, 15)));
        Thread.sleep(5);
        Expense sameDaySecond = expenseRepository.saveAndFlush(new Expense(
                USER_A, new BigDecimal("300.00"), "INR", "Swiggy", null,
                ExpenseCategory.FOOD, LocalDate.of(2026, 12, 15)));
        expenseRepository.saveAndFlush(new Expense(
                USER_B, new BigDecimal("999.00"), "INR", "OtherUser", null,
                ExpenseCategory.FOOD, LocalDate.of(2026, 12, 19)));

        entityManager.clear();

        List<Expense> userAExpenses = expenseRepository.findByUserIdOrderByExpenseDateDescCreatedAtDesc(USER_A);

        assertThat(userAExpenses)
                .extracting(Expense::getId)
                .containsExactly(sameDaySecond.getId(), sameDayFirst.getId(), older.getId());
    }

    @Test
    void filterByDateRangeCategoryAndMerchant_respectsInclusiveBoundariesAndLeapYear() {
        Expense leapDay = expenseRepository.saveAndFlush(new Expense(
                USER_A, new BigDecimal("150.00"), "INR", "Swiggy Express", null,
                ExpenseCategory.FOOD, LocalDate.of(2024, 2, 29)));
        Expense marchFirst = expenseRepository.saveAndFlush(new Expense(
                USER_A, new BigDecimal("250.00"), "INR", "Swiggy Instamart", null,
                ExpenseCategory.GROCERIES, LocalDate.of(2024, 3, 1)));
        Expense aprilFirst = expenseRepository.saveAndFlush(new Expense(
                USER_A, new BigDecimal("2000.00"), "INR", "Electricity", null,
                ExpenseCategory.UTILITIES, LocalDate.of(2024, 4, 1)));
        expenseRepository.saveAndFlush(new Expense(
                USER_B, new BigDecimal("400.00"), "INR", "Swiggy", null,
                ExpenseCategory.FOOD, LocalDate.of(2024, 2, 29)));

        entityManager.clear();

        List<Expense> dateFiltered = expenseRepository
                .findByUserIdAndExpenseDateBetweenOrderByExpenseDateDescCreatedAtDesc(
                        USER_A, LocalDate.of(2024, 2, 29), LocalDate.of(2024, 3, 1));
        assertThat(dateFiltered)
                .extracting(Expense::getId)
                .containsExactly(marchFirst.getId(), leapDay.getId());

        List<Expense> categoryFiltered = expenseRepository
                .findByUserIdAndCategoryOrderByExpenseDateDescCreatedAtDesc(USER_A, ExpenseCategory.UTILITIES);
        assertThat(categoryFiltered)
                .extracting(Expense::getId)
                .containsExactly(aprilFirst.getId());

        List<Expense> combinedFiltered = expenseRepository
                .findByUserIdAndCategoryAndExpenseDateBetweenOrderByExpenseDateDescCreatedAtDesc(
                        USER_A, ExpenseCategory.FOOD, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 29));
        assertThat(combinedFiltered)
                .extracting(Expense::getId)
                .containsExactly(leapDay.getId());

        List<Expense> merchantFiltered = expenseRepository
                .findByUserIdAndMerchantContainingIgnoreCaseOrderByExpenseDateDescCreatedAtDesc(USER_A, "swiggy");
        assertThat(merchantFiltered)
                .extracting(Expense::getId)
                .containsExactly(marchFirst.getId(), leapDay.getId());
    }

    @Test
    void updateAndDelete_updatesVersionAndTimestampAndDeletesOnlyTarget() throws InterruptedException {
        Expense saved = expenseRepository.saveAndFlush(new Expense(
                USER_A, new BigDecimal("500.00"), "INR", "Swiggy", "Lunch",
                ExpenseCategory.FOOD, LocalDate.of(2026, 12, 18)));
        Instant initialUpdatedAt = saved.getUpdatedAt();
        Long initialVersion = saved.getVersion();

        Thread.sleep(5);
        saved.updateDetails(
                new BigDecimal("550.25"), "INR", "Zomato", "Dinner",
                ExpenseCategory.FOOD, LocalDate.of(2026, 12, 19));
        expenseRepository.saveAndFlush(saved);
        entityManager.clear();

        Expense reloaded = expenseRepository.findByIdAndUserId(saved.getId(), USER_A).orElseThrow();
        assertThat(reloaded.getAmount()).isEqualByComparingTo("550.25");
        assertThat(reloaded.getMerchant()).isEqualTo("Zomato");
        assertThat(reloaded.getVersion()).isGreaterThan(initialVersion);
        assertThat(reloaded.getUpdatedAt()).isAfterOrEqualTo(initialUpdatedAt);

        expenseRepository.delete(reloaded);
        expenseRepository.flush();
        entityManager.clear();

        assertThat(expenseRepository.findByIdAndUserId(saved.getId(), USER_A)).isEmpty();
    }

    @Test
    void persistNullUserIdViaNativeSql_violatesNotNullConstraint() {
        assertThatThrownBy(() -> {
            entityManager.getEntityManager()
                    .createNativeQuery("""
                            INSERT INTO expenses (id, user_id, amount, currency, category, expense_date, created_at, updated_at, version)
                            VALUES (RANDOM_UUID(), NULL, 100.00, 'INR', 'FOOD', CURRENT_DATE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)
                            """)
                    .executeUpdate();
            entityManager.flush();
        }).isInstanceOfAny(DataIntegrityViolationException.class, jakarta.persistence.PersistenceException.class);
    }
}
