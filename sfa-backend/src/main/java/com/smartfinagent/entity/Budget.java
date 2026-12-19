package com.smartfinagent.entity;

import com.smartfinagent.util.MoneyConstants;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
        name = "budgets",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_budgets_user_scope_month",
                        columnNames = {"user_id", "scope_key", "budget_month"}
                )
        },
        indexes = {
                @Index(name = "idx_budgets_user_month", columnList = "user_id, budget_month")
        }
)
public class Budget {

    public static final String OVERALL_SCOPE_KEY = "OVERALL";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, length = 100)
    private String userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", length = 40)
    private ExpenseCategory category;

    @Column(name = "scope_key", nullable = false, length = 40)
    private String scopeKey;

    @Column(name = "monthly_limit", nullable = false, precision = 14, scale = 2)
    private BigDecimal monthlyLimit;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency = MoneyConstants.DEFAULT_CURRENCY;

    @Column(name = "budget_month", nullable = false)
    private LocalDate budgetMonth;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected Budget() {
        // Required by JPA
    }

    public Budget(
            String userId,
            ExpenseCategory category,
            BigDecimal monthlyLimit,
            String currency,
            YearMonth budgetMonth
    ) {
        this.userId = Objects.requireNonNull(userId, "userId must not be null");
        this.category = category;
        this.scopeKey = toScopeKey(category);
        this.monthlyLimit = MoneyConstants.normalizeAmount(
                Objects.requireNonNull(monthlyLimit, "monthlyLimit must not be null"));
        this.currency = MoneyConstants.normalizeCurrency(currency);
        this.budgetMonth = normalizeMonth(Objects.requireNonNull(budgetMonth, "budgetMonth must not be null"));
    }

    public static String toScopeKey(ExpenseCategory category) {
        return category != null ? category.name() : OVERALL_SCOPE_KEY;
    }

    public static LocalDate normalizeMonth(YearMonth yearMonth) {
        return yearMonth.atDay(1);
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.scopeKey = toScopeKey(this.category);
        this.monthlyLimit = MoneyConstants.normalizeAmount(this.monthlyLimit);
        this.currency = MoneyConstants.normalizeCurrency(this.currency);
        this.budgetMonth = this.budgetMonth.withDayOfMonth(1);
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.scopeKey = toScopeKey(this.category);
        this.monthlyLimit = MoneyConstants.normalizeAmount(this.monthlyLimit);
        this.currency = MoneyConstants.normalizeCurrency(this.currency);
        this.budgetMonth = this.budgetMonth.withDayOfMonth(1);
        this.updatedAt = Instant.now();
    }

    public void updateLimit(BigDecimal monthlyLimit, String currency) {
        this.monthlyLimit = MoneyConstants.normalizeAmount(
                Objects.requireNonNull(monthlyLimit, "monthlyLimit must not be null"));
        this.currency = MoneyConstants.normalizeCurrency(currency);
    }

    public boolean isOverall() {
        return category == null;
    }

    public YearMonth getYearMonth() {
        return YearMonth.from(budgetMonth);
    }

    public UUID getId() {
        return id;
    }

    public String getUserId() {
        return userId;
    }

    public ExpenseCategory getCategory() {
        return category;
    }

    public String getScopeKey() {
        return scopeKey;
    }

    public BigDecimal getMonthlyLimit() {
        return monthlyLimit;
    }

    public String getCurrency() {
        return currency;
    }

    public LocalDate getBudgetMonth() {
        return budgetMonth;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Long getVersion() {
        return version;
    }
}
