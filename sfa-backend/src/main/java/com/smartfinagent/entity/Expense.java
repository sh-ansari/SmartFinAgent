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
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
        name = "expenses",
        indexes = {
                @Index(name = "idx_expenses_user_date", columnList = "user_id, expense_date"),
                @Index(name = "idx_expenses_user_category", columnList = "user_id, category")
        }
)
public class Expense {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, length = 100)
    private String userId;

    @Column(name = "amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency = MoneyConstants.DEFAULT_CURRENCY;

    @Column(name = "merchant", length = 150)
    private String merchant;

    @Column(name = "description", length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 40)
    private ExpenseCategory category;

    @Column(name = "expense_date", nullable = false)
    private LocalDate expenseDate;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected Expense() {
        // Required by JPA
    }

    public Expense(
            String userId,
            BigDecimal amount,
            String currency,
            String merchant,
            String description,
            ExpenseCategory category,
            LocalDate expenseDate
    ) {
        this.userId = Objects.requireNonNull(userId, "userId must not be null");
        this.amount = MoneyConstants.normalizeAmount(Objects.requireNonNull(amount, "amount must not be null"));
        this.currency = MoneyConstants.normalizeCurrency(currency);
        this.merchant = MoneyConstants.normalizeOptionalText(merchant);
        this.description = MoneyConstants.normalizeOptionalText(description);
        this.category = Objects.requireNonNull(category, "category must not be null");
        this.expenseDate = Objects.requireNonNull(expenseDate, "expenseDate must not be null");
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.amount = MoneyConstants.normalizeAmount(this.amount);
        this.currency = MoneyConstants.normalizeCurrency(this.currency);
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.amount = MoneyConstants.normalizeAmount(this.amount);
        this.currency = MoneyConstants.normalizeCurrency(this.currency);
        this.updatedAt = Instant.now();
    }

    public void updateDetails(
            BigDecimal amount,
            String currency,
            String merchant,
            String description,
            ExpenseCategory category,
            LocalDate expenseDate
    ) {
        this.amount = MoneyConstants.normalizeAmount(Objects.requireNonNull(amount, "amount must not be null"));
        this.currency = MoneyConstants.normalizeCurrency(currency);
        this.merchant = MoneyConstants.normalizeOptionalText(merchant);
        this.description = MoneyConstants.normalizeOptionalText(description);
        this.category = Objects.requireNonNull(category, "category must not be null");
        this.expenseDate = Objects.requireNonNull(expenseDate, "expenseDate must not be null");
    }

    public UUID getId() {
        return id;
    }

    public String getUserId() {
        return userId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getMerchant() {
        return merchant;
    }

    public String getDescription() {
        return description;
    }

    public ExpenseCategory getCategory() {
        return category;
    }

    public LocalDate getExpenseDate() {
        return expenseDate;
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
