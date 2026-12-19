package com.smartfinagent.service;

import com.smartfinagent.dto.BudgetAlertResponse;
import com.smartfinagent.dto.BudgetAlertsCheckResponse;
import com.smartfinagent.dto.BudgetResponse;
import com.smartfinagent.dto.BudgetUtilizationResponse;
import com.smartfinagent.dto.CreateBudgetRequest;
import com.smartfinagent.dto.UpdateBudgetRequest;
import com.smartfinagent.entity.Budget;
import com.smartfinagent.entity.BudgetAlertEvent;
import com.smartfinagent.entity.Expense;
import com.smartfinagent.exception.ConflictException;
import com.smartfinagent.exception.InvalidExpenseException;
import com.smartfinagent.exception.ResourceNotFoundException;
import com.smartfinagent.repository.BudgetAlertEventRepository;
import com.smartfinagent.repository.BudgetRepository;
import com.smartfinagent.repository.ExpenseRepository;
import com.smartfinagent.util.MoneyConstants;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BudgetService {

    public static final List<Integer> ALERT_THRESHOLDS = List.of(50, 75, 90, 100);
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(
            MoneyConstants.MONEY_SCALE, MoneyConstants.DEFAULT_ROUNDING_MODE);

    private final BudgetRepository budgetRepository;
    private final BudgetAlertEventRepository budgetAlertEventRepository;
    private final ExpenseRepository expenseRepository;
    private final Clock clock;

    public BudgetService(
            BudgetRepository budgetRepository,
            BudgetAlertEventRepository budgetAlertEventRepository,
            ExpenseRepository expenseRepository,
            Clock clock
    ) {
        this.budgetRepository = budgetRepository;
        this.budgetAlertEventRepository = budgetAlertEventRepository;
        this.expenseRepository = expenseRepository;
        this.clock = clock;
    }

    @Transactional
    public BudgetResponse createBudget(String userId, CreateBudgetRequest request) {
        String scopedUser = requireUserId(userId);
        if (request == null) {
            throw new InvalidExpenseException("Budget request must not be null");
        }
        BigDecimal normalizedLimit = validateAndNormalizeLimit(request.monthlyLimit());
        String currency = validateAndNormalizeCurrency(request.currency());
        YearMonth month = request.budgetMonth() != null ? request.budgetMonth() : YearMonth.now(clock);
        LocalDate normalizedMonth = Budget.normalizeMonth(month);
        String scopeKey = Budget.toScopeKey(request.category());

        if (budgetRepository.existsByUserIdAndScopeKeyAndBudgetMonth(scopedUser, scopeKey, normalizedMonth)) {
            throw new ConflictException("A " + scopeKey + " budget already exists for " + month);
        }

        Budget budget = new Budget(scopedUser, request.category(), normalizedLimit, currency, month);
        return BudgetResponse.from(budgetRepository.save(budget));
    }

    @Transactional(readOnly = true)
    public BudgetResponse getBudgetById(String userId, UUID budgetId) {
        Budget budget = findOwnedBudget(requireUserId(userId), requireBudgetId(budgetId));
        return BudgetResponse.from(budget);
    }

    @Transactional(readOnly = true)
    public List<BudgetResponse> getBudgets(String userId, YearMonth targetMonth) {
        String scopedUser = requireUserId(userId);
        List<Budget> budgets = targetMonth != null
                ? budgetRepository.findByUserIdAndBudgetMonthOrderByScopeKeyAsc(
                        scopedUser, Budget.normalizeMonth(targetMonth))
                : budgetRepository.findByUserIdOrderByBudgetMonthDescScopeKeyAsc(scopedUser);
        return budgets.stream().map(BudgetResponse::from).toList();
    }

    @Transactional
    public BudgetResponse updateBudget(String userId, UUID budgetId, UpdateBudgetRequest request) {
        String scopedUser = requireUserId(userId);
        if (request == null) {
            throw new InvalidExpenseException("Budget update request must not be null");
        }
        Budget existing = findOwnedBudget(scopedUser, requireBudgetId(budgetId));
        BigDecimal normalizedLimit = validateAndNormalizeLimit(request.monthlyLimit());
        String currency = validateAndNormalizeCurrency(request.currency());

        existing.updateLimit(normalizedLimit, currency);
        return BudgetResponse.from(budgetRepository.save(existing));
    }

    @Transactional
    public void deleteBudget(String userId, UUID budgetId) {
        String scopedUser = requireUserId(userId);
        Budget existing = findOwnedBudget(scopedUser, requireBudgetId(budgetId));
        budgetAlertEventRepository.deleteByBudgetIdAndUserId(existing.getId(), scopedUser);
        budgetRepository.delete(existing);
    }

    @Transactional(readOnly = true)
    public List<BudgetUtilizationResponse> getBudgetUtilization(String userId, YearMonth targetMonth) {
        String scopedUser = requireUserId(userId);
        YearMonth month = targetMonth != null ? targetMonth : YearMonth.now(clock);
        LocalDate startDate = month.atDay(1);
        LocalDate endDate = month.atEndOfMonth();

        List<Budget> budgets = budgetRepository.findByUserIdAndBudgetMonthOrderByScopeKeyAsc(scopedUser, startDate);
        if (budgets.isEmpty()) {
            return List.of();
        }
        List<Expense> monthExpenses = expenseRepository
                .findByUserIdAndExpenseDateBetweenOrderByExpenseDateDescCreatedAtDesc(scopedUser, startDate, endDate);

        return budgets.stream()
                .map(budget -> calculateUtilization(budget, month, monthExpenses))
                .toList();
    }

    @Transactional
    public BudgetAlertsCheckResponse checkBudgetAlerts(String userId, YearMonth targetMonth) {
        String scopedUser = requireUserId(userId);
        YearMonth month = targetMonth != null ? targetMonth : YearMonth.now(clock);
        LocalDate normalizedMonth = month.atDay(1);
        LocalDate endDate = month.atEndOfMonth();

        List<Budget> budgets = budgetRepository.findByUserIdAndBudgetMonthOrderByScopeKeyAsc(
                scopedUser, normalizedMonth);
        if (budgets.isEmpty()) {
            return new BudgetAlertsCheckResponse(month.getYear(), month.getMonthValue(), List.of(), List.of());
        }

        List<Expense> monthExpenses = expenseRepository
                .findByUserIdAndExpenseDateBetweenOrderByExpenseDateDescCreatedAtDesc(
                        scopedUser, normalizedMonth, endDate);

        List<BudgetAlertEvent> existingEvents = budgetAlertEventRepository
                .findByUserIdAndBudgetMonthOrderByTriggeredAtAscThresholdPercentAsc(scopedUser, normalizedMonth);
        Map<AlertKey, BudgetAlertEvent> eventsByKey = new HashMap<>();
        for (BudgetAlertEvent event : existingEvents) {
            eventsByKey.put(new AlertKey(event.getBudgetId(), event.getThresholdPercent()), event);
        }

        List<BudgetAlertResponse> newlyTriggered = new ArrayList<>();
        List<BudgetAlertResponse> activeAlerts = new ArrayList<>();
        Instant now = Instant.now(clock);

        for (Budget budget : budgets) {
            BudgetUtilizationResponse utilization = calculateUtilization(budget, month, monthExpenses);
            for (int threshold : utilization.reachedThresholds()) {
                AlertKey key = new AlertKey(budget.getId(), threshold);
                BudgetAlertEvent event = eventsByKey.get(key);
                if (event == null) {
                    event = budgetAlertEventRepository.save(new BudgetAlertEvent(
                            budget.getId(),
                            scopedUser,
                            normalizedMonth,
                            threshold,
                            utilization.utilizationPercent(),
                            utilization.spentAmount(),
                            budget.getMonthlyLimit(),
                            budget.getCurrency(),
                            now
                    ));
                    eventsByKey.put(key, event);
                    newlyTriggered.add(BudgetAlertResponse.from(event, budget.getCategory(), budget.getScopeKey()));
                }
                activeAlerts.add(BudgetAlertResponse.from(event, budget.getCategory(), budget.getScopeKey()));
            }
        }

        return new BudgetAlertsCheckResponse(month.getYear(), month.getMonthValue(), newlyTriggered, activeAlerts);
    }

    private BudgetUtilizationResponse calculateUtilization(
            Budget budget,
            YearMonth month,
            List<Expense> monthExpenses
    ) {
        BigDecimal spent = ZERO_MONEY;
        int excludedOtherCurrency = 0;

        for (Expense expense : monthExpenses) {
            boolean categoryMatches = budget.isOverall() || budget.getCategory() == expense.getCategory();
            if (!categoryMatches) {
                continue;
            }
            if (!budget.getCurrency().equals(expense.getCurrency())) {
                excludedOtherCurrency++;
                continue;
            }
            spent = spent.add(MoneyConstants.normalizeAmount(expense.getAmount()));
        }

        BigDecimal limit = MoneyConstants.normalizeAmount(budget.getMonthlyLimit());
        BigDecimal remaining = MoneyConstants.normalizeAmount(limit.subtract(spent));
        boolean overBudget = spent.compareTo(limit) > 0;
        BigDecimal overrun = overBudget ? MoneyConstants.normalizeAmount(spent.subtract(limit)) : ZERO_MONEY;
        BigDecimal utilizationPercent = spent.multiply(ONE_HUNDRED)
                .divide(limit, MoneyConstants.MONEY_SCALE, MoneyConstants.DEFAULT_ROUNDING_MODE);

        List<Integer> reached = new ArrayList<>();
        Integer highestReached = null;
        for (int threshold : ALERT_THRESHOLDS) {
            if (utilizationPercent.compareTo(BigDecimal.valueOf(threshold)) >= 0) {
                reached.add(threshold);
                highestReached = threshold;
            }
        }

        return new BudgetUtilizationResponse(
                budget.getId(),
                budget.getCategory(),
                budget.getScopeKey(),
                month.getYear(),
                month.getMonthValue(),
                budget.getCurrency(),
                limit,
                MoneyConstants.normalizeAmount(spent),
                remaining,
                overrun,
                utilizationPercent,
                overBudget,
                highestReached,
                reached,
                excludedOtherCurrency
        );
    }

    private Budget findOwnedBudget(String userId, UUID budgetId) {
        return budgetRepository.findByIdAndUserId(budgetId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Budget not found for id: " + budgetId));
    }

    private String requireUserId(String userId) {
        String trimmed = MoneyConstants.normalizeOptionalText(userId);
        if (trimmed == null) {
            throw new InvalidExpenseException("User scope is required");
        }
        return trimmed;
    }

    private UUID requireBudgetId(UUID budgetId) {
        if (budgetId == null) {
            throw new InvalidExpenseException("Budget ID is required");
        }
        return budgetId;
    }

    private BigDecimal validateAndNormalizeLimit(BigDecimal rawLimit) {
        if (rawLimit == null) {
            throw new InvalidExpenseException("Monthly limit is required");
        }
        if (rawLimit.scale() > MoneyConstants.MONEY_SCALE) {
            throw new InvalidExpenseException("Monthly limit must have at most 2 decimal places");
        }
        BigDecimal normalized = MoneyConstants.normalizeAmount(rawLimit);
        if (normalized.compareTo(MoneyConstants.MIN_AMOUNT) < 0) {
            throw new InvalidExpenseException("Monthly limit must be at least 0.01");
        }
        if (normalized.compareTo(MoneyConstants.MAX_AMOUNT) > 0) {
            throw new InvalidExpenseException("Monthly limit exceeds maximum allowed value");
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

    private record AlertKey(UUID budgetId, int thresholdPercent) {
    }
}
