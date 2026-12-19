package com.smartfinagent.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartfinagent.dto.CreateExpenseRequest;
import com.smartfinagent.dto.ExpenseResponse;
import com.smartfinagent.dto.UpdateExpenseRequest;
import com.smartfinagent.entity.Expense;
import com.smartfinagent.entity.ExpenseCategory;
import com.smartfinagent.exception.InvalidExpenseException;
import com.smartfinagent.exception.ResourceNotFoundException;
import com.smartfinagent.repository.ExpenseRepository;
import com.smartfinagent.util.MoneyConstants;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExpenseServiceTest {

    private static final String USER_ID = "user-123";
    // 2026-12-19T18:45:00Z -> 2026-12-20T00:15:00+05:30 in Asia/Kolkata
    private static final Instant FIXED_INSTANT = Instant.parse("2026-12-19T18:45:00Z");
    private static final LocalDate EXPECTED_IST_DATE = LocalDate.of(2026, 12, 20);

    @Mock
    private ExpenseRepository expenseRepository;

    private ExpenseService expenseService;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(FIXED_INSTANT, MoneyConstants.DEFAULT_ZONE_ID);
        expenseService = new ExpenseService(expenseRepository, fixedClock);
    }

    @Test
    void createExpense_usesDefaultCurrencyAndClockDateInAsiaKolkataWhenOmitted() {
        CreateExpenseRequest request = new CreateExpenseRequest(
                new BigDecimal("500"),
                null,
                "  Swiggy  ",
                "  Dinner order  ",
                ExpenseCategory.FOOD,
                null
        );

        when(expenseRepository.save(any(Expense.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ExpenseResponse response = expenseService.createExpense(USER_ID, request);

        ArgumentCaptor<Expense> captor = ArgumentCaptor.forClass(Expense.class);
        verify(expenseRepository).save(captor.capture());
        Expense saved = captor.getValue();

        assertThat(saved.getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getAmount()).isEqualByComparingTo("500.00");
        assertThat(saved.getAmount().scale()).isEqualTo(2);
        assertThat(saved.getCurrency()).isEqualTo("INR");
        assertThat(saved.getMerchant()).isEqualTo("Swiggy");
        assertThat(saved.getDescription()).isEqualTo("Dinner order");
        assertThat(saved.getCategory()).isEqualTo(ExpenseCategory.FOOD);
        assertThat(saved.getExpenseDate()).isEqualTo(EXPECTED_IST_DATE);

        assertThat(response.amount()).isEqualByComparingTo("500.00");
        assertThat(response.currency()).isEqualTo("INR");
        assertThat(response.expenseDate()).isEqualTo(EXPECTED_IST_DATE);
    }

    @Test
    void createExpense_preservesProvidedDateAndNormalizesCurrency() {
        LocalDate explicitDate = LocalDate.of(2026, 12, 18);
        CreateExpenseRequest request = new CreateExpenseRequest(
                new BigDecimal("2000.5"),
                " usd ",
                "Electricity Board",
                "Monthly bill",
                ExpenseCategory.UTILITIES,
                explicitDate
        );

        when(expenseRepository.save(any(Expense.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ExpenseResponse response = expenseService.createExpense(USER_ID, request);

        assertThat(response.amount()).isEqualByComparingTo("2000.50");
        assertThat(response.amount().scale()).isEqualTo(2);
        assertThat(response.currency()).isEqualTo("USD");
        assertThat(response.expenseDate()).isEqualTo(explicitDate);
    }

    @Test
    void createExpense_rejectsBlankUserId() {
        CreateExpenseRequest request = validCreateRequest();

        assertThatThrownBy(() -> expenseService.createExpense("   ", request))
                .isInstanceOf(InvalidExpenseException.class)
                .hasMessageContaining("User scope");
        verify(expenseRepository, never()).save(any());
    }

    @Test
    void createExpense_rejectsNullRequest() {
        assertThatThrownBy(() -> expenseService.createExpense(USER_ID, null))
                .isInstanceOf(InvalidExpenseException.class)
                .hasMessageContaining("must not be null");
        verify(expenseRepository, never()).save(any());
    }

    @Test
    void createExpense_rejectsNullOrZeroOrNegativeOrExcessScaleOrOverflowAmount() {
        assertThatThrownBy(() -> expenseService.createExpense(USER_ID, new CreateExpenseRequest(
                null, "INR", "Swiggy", null, ExpenseCategory.FOOD, EXPECTED_IST_DATE)))
                .isInstanceOf(InvalidExpenseException.class)
                .hasMessageContaining("required");

        assertThatThrownBy(() -> expenseService.createExpense(USER_ID, new CreateExpenseRequest(
                BigDecimal.ZERO, "INR", "Swiggy", null, ExpenseCategory.FOOD, EXPECTED_IST_DATE)))
                .isInstanceOf(InvalidExpenseException.class)
                .hasMessageContaining("0.01");

        assertThatThrownBy(() -> expenseService.createExpense(USER_ID, new CreateExpenseRequest(
                new BigDecimal("-10.00"), "INR", "Swiggy", null, ExpenseCategory.FOOD, EXPECTED_IST_DATE)))
                .isInstanceOf(InvalidExpenseException.class)
                .hasMessageContaining("0.01");

        assertThatThrownBy(() -> expenseService.createExpense(USER_ID, new CreateExpenseRequest(
                new BigDecimal("10.123"), "INR", "Swiggy", null, ExpenseCategory.FOOD, EXPECTED_IST_DATE)))
                .isInstanceOf(InvalidExpenseException.class)
                .hasMessageContaining("2 decimal places");

        assertThatThrownBy(() -> expenseService.createExpense(USER_ID, new CreateExpenseRequest(
                new BigDecimal("1000000000000.00"), "INR", "Swiggy", null, ExpenseCategory.FOOD, EXPECTED_IST_DATE)))
                .isInstanceOf(InvalidExpenseException.class)
                .hasMessageContaining("maximum");

        verify(expenseRepository, never()).save(any());
    }

    @Test
    void createExpense_rejectsInvalidCurrencyCode() {
        CreateExpenseRequest request = new CreateExpenseRequest(
                new BigDecimal("100.00"),
                "RUPEE",
                "Store",
                null,
                ExpenseCategory.SHOPPING,
                EXPECTED_IST_DATE
        );

        assertThatThrownBy(() -> expenseService.createExpense(USER_ID, request))
                .isInstanceOf(InvalidExpenseException.class)
                .hasMessageContaining("3-letter uppercase ISO code");
        verify(expenseRepository, never()).save(any());
    }

    @Test
    void createExpense_rejectsNullCategory() {
        CreateExpenseRequest request = new CreateExpenseRequest(
                new BigDecimal("100.00"),
                "INR",
                "Store",
                null,
                null,
                EXPECTED_IST_DATE
        );

        assertThatThrownBy(() -> expenseService.createExpense(USER_ID, request))
                .isInstanceOf(InvalidExpenseException.class)
                .hasMessageContaining("category");
        verify(expenseRepository, never()).save(any());
    }

    @Test
    void getExpenseById_returnsOwnedExpense() {
        UUID id = UUID.randomUUID();
        Expense expense = sampleExpense("Swiggy", ExpenseCategory.FOOD, new BigDecimal("350.00"), EXPECTED_IST_DATE);
        when(expenseRepository.findByIdAndUserId(id, USER_ID)).thenReturn(Optional.of(expense));

        ExpenseResponse response = expenseService.getExpenseById(USER_ID, id);

        assertThat(response.merchant()).isEqualTo("Swiggy");
        assertThat(response.amount()).isEqualByComparingTo("350.00");
        assertThat(response.category()).isEqualTo(ExpenseCategory.FOOD);
    }

    @Test
    void getExpenseById_throwsNotFoundWhenMissingOrNotOwned() {
        UUID id = UUID.randomUUID();
        when(expenseRepository.findByIdAndUserId(id, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> expenseService.getExpenseById(USER_ID, id))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining(id.toString());
    }

    @Test
    void getExpenseById_rejectsNullExpenseId() {
        assertThatThrownBy(() -> expenseService.getExpenseById(USER_ID, null))
                .isInstanceOf(InvalidExpenseException.class)
                .hasMessageContaining("Expense ID");
        verify(expenseRepository, never()).findByIdAndUserId(any(), any());
    }

    @Test
    void getExpenses_dispatchesToCorrectRepositoryQueryForAllFilterCombinations() {
        LocalDate start = LocalDate.of(2026, 12, 1);
        LocalDate end = LocalDate.of(2026, 12, 31);
        Expense swiggy = sampleExpense("Swiggy Instamart", ExpenseCategory.FOOD, new BigDecimal("250.00"), start);
        Expense zomato = sampleExpense("Zomato", ExpenseCategory.FOOD, new BigDecimal("400.00"), end);

        when(expenseRepository.findByUserIdOrderByExpenseDateDescCreatedAtDesc(USER_ID))
                .thenReturn(List.of(zomato, swiggy));
        when(expenseRepository.findByUserIdAndExpenseDateBetweenOrderByExpenseDateDescCreatedAtDesc(USER_ID, start, end))
                .thenReturn(List.of(zomato, swiggy));
        when(expenseRepository.findByUserIdAndCategoryOrderByExpenseDateDescCreatedAtDesc(USER_ID, ExpenseCategory.FOOD))
                .thenReturn(List.of(zomato, swiggy));
        when(expenseRepository.findByUserIdAndCategoryAndExpenseDateBetweenOrderByExpenseDateDescCreatedAtDesc(
                USER_ID, ExpenseCategory.FOOD, start, end))
                .thenReturn(List.of(zomato, swiggy));

        assertThat(expenseService.getExpenses(USER_ID, null, null, null, null)).hasSize(2);
        assertThat(expenseService.getExpenses(USER_ID, start, end, null, null)).hasSize(2);
        assertThat(expenseService.getExpenses(USER_ID, null, null, ExpenseCategory.FOOD, null)).hasSize(2);
        assertThat(expenseService.getExpenses(USER_ID, start, end, ExpenseCategory.FOOD, "swiggy"))
                .hasSize(1)
                .first()
                .extracting(ExpenseResponse::merchant)
                .isEqualTo("Swiggy Instamart");
    }

    @Test
    void getExpenses_rejectsPartialOrInvertedDateRange() {
        LocalDate start = LocalDate.of(2026, 12, 10);
        LocalDate end = LocalDate.of(2026, 12, 5);

        assertThatThrownBy(() -> expenseService.getExpenses(USER_ID, start, null, null, null))
                .isInstanceOf(InvalidExpenseException.class)
                .hasMessageContaining("together");

        assertThatThrownBy(() -> expenseService.getExpenses(USER_ID, null, end, null, null))
                .isInstanceOf(InvalidExpenseException.class)
                .hasMessageContaining("together");

        assertThatThrownBy(() -> expenseService.getExpenses(USER_ID, start, end, null, null))
                .isInstanceOf(InvalidExpenseException.class)
                .hasMessageContaining("startDate must not be after endDate");
    }

    @Test
    void updateExpense_updatesOwnedExpenseAndPersists() {
        UUID id = UUID.randomUUID();
        Expense existing = sampleExpense("Swiggy", ExpenseCategory.FOOD, new BigDecimal("500.00"), EXPECTED_IST_DATE);
        LocalDate newDate = LocalDate.of(2026, 12, 15);
        UpdateExpenseRequest request = new UpdateExpenseRequest(
                new BigDecimal("650.75"),
                "INR",
                "  Zomato  ",
                "  Updated lunch  ",
                ExpenseCategory.ENTERTAINMENT,
                newDate
        );

        when(expenseRepository.findByIdAndUserId(id, USER_ID)).thenReturn(Optional.of(existing));
        when(expenseRepository.save(existing)).thenReturn(existing);

        ExpenseResponse response = expenseService.updateExpense(USER_ID, id, request);

        assertThat(response.amount()).isEqualByComparingTo("650.75");
        assertThat(response.merchant()).isEqualTo("Zomato");
        assertThat(response.description()).isEqualTo("Updated lunch");
        assertThat(response.category()).isEqualTo(ExpenseCategory.ENTERTAINMENT);
        assertThat(response.expenseDate()).isEqualTo(newDate);
        verify(expenseRepository).save(existing);
    }

    @Test
    void updateExpense_rejectsMissingExpenseDateAndMissingRecord() {
        UUID id = UUID.randomUUID();
        Expense existing = sampleExpense("Swiggy", ExpenseCategory.FOOD, new BigDecimal("500.00"), EXPECTED_IST_DATE);
        when(expenseRepository.findByIdAndUserId(id, USER_ID)).thenReturn(Optional.of(existing));

        UpdateExpenseRequest missingDate = new UpdateExpenseRequest(
                new BigDecimal("100.00"), "INR", "Swiggy", null, ExpenseCategory.FOOD, null);

        assertThatThrownBy(() -> expenseService.updateExpense(USER_ID, id, missingDate))
                .isInstanceOf(InvalidExpenseException.class)
                .hasMessageContaining("Expense date is required");
        verify(expenseRepository, never()).save(any());

        UUID otherId = UUID.randomUUID();
        when(expenseRepository.findByIdAndUserId(otherId, USER_ID)).thenReturn(Optional.empty());
        UpdateExpenseRequest validUpdate = new UpdateExpenseRequest(
                new BigDecimal("100.00"), "INR", "Swiggy", null, ExpenseCategory.FOOD, EXPECTED_IST_DATE);

        assertThatThrownBy(() -> expenseService.updateExpense(USER_ID, otherId, validUpdate))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deleteExpense_deletesOwnedExpenseAndThrowsWhenNotOwned() {
        UUID id = UUID.randomUUID();
        Expense existing = sampleExpense("Swiggy", ExpenseCategory.FOOD, new BigDecimal("500.00"), EXPECTED_IST_DATE);
        when(expenseRepository.findByIdAndUserId(id, USER_ID)).thenReturn(Optional.of(existing));

        expenseService.deleteExpense(USER_ID, id);
        verify(expenseRepository).delete(existing);

        UUID otherId = UUID.randomUUID();
        when(expenseRepository.findByIdAndUserId(otherId, USER_ID)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> expenseService.deleteExpense(USER_ID, otherId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private CreateExpenseRequest validCreateRequest() {
        return new CreateExpenseRequest(
                new BigDecimal("500.00"),
                "INR",
                "Swiggy",
                "Dinner",
                ExpenseCategory.FOOD,
                EXPECTED_IST_DATE
        );
    }

    private Expense sampleExpense(String merchant, ExpenseCategory category, BigDecimal amount, LocalDate date) {
        return new Expense(USER_ID, amount, "INR", merchant, "desc", category, date);
    }
}
