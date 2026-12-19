package com.smartfinagent.service;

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
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExpenseService {

    private final ExpenseRepository expenseRepository;
    private final Clock clock;

    public ExpenseService(ExpenseRepository expenseRepository, Clock clock) {
        this.expenseRepository = expenseRepository;
        this.clock = clock;
    }

    @Transactional
    public ExpenseResponse createExpense(String userId, CreateExpenseRequest request) {
        String scopedUser = requireUserId(userId);
        if (request == null) {
            throw new InvalidExpenseException("Expense request must not be null");
        }
        BigDecimal normalizedAmount = validateAndNormalizeAmount(request.amount());
        String currency = validateAndNormalizeCurrency(request.currency());
        ExpenseCategory category = requireCategory(request.category());
        LocalDate expenseDate = request.expenseDate() != null ? request.expenseDate() : LocalDate.now(clock);

        Expense entity = new Expense(
                scopedUser,
                normalizedAmount,
                currency,
                request.merchant(),
                request.description(),
                category,
                expenseDate
        );
        return ExpenseResponse.from(expenseRepository.save(entity));
    }

    @Transactional(readOnly = true)
    public ExpenseResponse getExpenseById(String userId, UUID expenseId) {
        Expense found = findOwnedExpense(requireUserId(userId), requireExpenseId(expenseId));
        return ExpenseResponse.from(found);
    }

    @Transactional(readOnly = true)
    public List<ExpenseResponse> getExpenses(
            String userId,
            LocalDate startDate,
            LocalDate endDate,
            ExpenseCategory category,
            String merchant
    ) {
        String scopedUser = requireUserId(userId);
        boolean hasStart = startDate != null;
        boolean hasEnd = endDate != null;
        if (hasStart != hasEnd) {
            throw new InvalidExpenseException("Both startDate and endDate must be provided together");
        }
        if (hasStart && startDate.isAfter(endDate)) {
            throw new InvalidExpenseException("startDate must not be after endDate");
        }

        List<Expense> results;
        if (hasStart && category != null) {
            results = expenseRepository
                    .findByUserIdAndCategoryAndExpenseDateBetweenOrderByExpenseDateDescCreatedAtDesc(
                            scopedUser, category, startDate, endDate);
        } else if (hasStart) {
            results = expenseRepository
                    .findByUserIdAndExpenseDateBetweenOrderByExpenseDateDescCreatedAtDesc(
                            scopedUser, startDate, endDate);
        } else if (category != null) {
            results = expenseRepository
                    .findByUserIdAndCategoryOrderByExpenseDateDescCreatedAtDesc(scopedUser, category);
        } else {
            results = expenseRepository.findByUserIdOrderByExpenseDateDescCreatedAtDesc(scopedUser);
        }

        String normalizedMerchant = MoneyConstants.normalizeOptionalText(merchant);
        if (normalizedMerchant != null) {
            String needle = normalizedMerchant.toLowerCase(Locale.ROOT);
            results = results.stream()
                    .filter(e -> e.getMerchant() != null
                            && e.getMerchant().toLowerCase(Locale.ROOT).contains(needle))
                    .toList();
        }

        return results.stream().map(ExpenseResponse::from).toList();
    }

    @Transactional
    public ExpenseResponse updateExpense(String userId, UUID expenseId, UpdateExpenseRequest request) {
        String scopedUser = requireUserId(userId);
        if (request == null) {
            throw new InvalidExpenseException("Expense update request must not be null");
        }
        Expense existing = findOwnedExpense(scopedUser, requireExpenseId(expenseId));
        BigDecimal normalizedAmount = validateAndNormalizeAmount(request.amount());
        String currency = validateAndNormalizeCurrency(request.currency());
        ExpenseCategory category = requireCategory(request.category());
        if (request.expenseDate() == null) {
            throw new InvalidExpenseException("Expense date is required");
        }

        existing.updateDetails(
                normalizedAmount,
                currency,
                request.merchant(),
                request.description(),
                category,
                request.expenseDate()
        );
        return ExpenseResponse.from(expenseRepository.save(existing));
    }

    @Transactional
    public void deleteExpense(String userId, UUID expenseId) {
        Expense existing = findOwnedExpense(requireUserId(userId), requireExpenseId(expenseId));
        expenseRepository.delete(existing);
    }

    private Expense findOwnedExpense(String userId, UUID expenseId) {
        return expenseRepository.findByIdAndUserId(expenseId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Expense not found for id: " + expenseId));
    }

    private String requireUserId(String userId) {
        String trimmed = MoneyConstants.normalizeOptionalText(userId);
        if (trimmed == null) {
            throw new InvalidExpenseException("User scope is required");
        }
        return trimmed;
    }

    private UUID requireExpenseId(UUID expenseId) {
        if (expenseId == null) {
            throw new InvalidExpenseException("Expense ID is required");
        }
        return expenseId;
    }

    private ExpenseCategory requireCategory(ExpenseCategory category) {
        if (category == null) {
            throw new InvalidExpenseException("Expense category is required");
        }
        return category;
    }

    private BigDecimal validateAndNormalizeAmount(BigDecimal rawAmount) {
        if (rawAmount == null) {
            throw new InvalidExpenseException("Expense amount is required");
        }
        if (rawAmount.scale() > MoneyConstants.MONEY_SCALE) {
            throw new InvalidExpenseException("Amount must have at most 2 decimal places");
        }
        BigDecimal normalized = MoneyConstants.normalizeAmount(rawAmount);
        if (normalized.compareTo(MoneyConstants.MIN_AMOUNT) < 0) {
            throw new InvalidExpenseException("Amount must be at least 0.01");
        }
        if (normalized.compareTo(MoneyConstants.MAX_AMOUNT) > 0) {
            throw new InvalidExpenseException("Amount exceeds maximum allowed value");
        }
        return normalized;
    }

    private String validateAndNormalizeCurrency(String rawCurrency) {
        String normalized = MoneyConstants.normalizeCurrency(rawCurrency);
        if (!normalized.matches("^[A-Z]{3}$")) {
            throw new InvalidExpenseException("Currency must be a 3-letter uppercase ISO code");
        }
        return normalized;
    }
}
