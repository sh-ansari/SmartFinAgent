package com.smartfinagent.entity;

import com.smartfinagent.util.MoneyConstants;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
        name = "budget_alert_events",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_budget_alert_event_unique",
                        columnNames = {"budget_id", "budget_month", "threshold_percent"}
                )
        },
        indexes = {
                @Index(name = "idx_budget_alert_events_user_month", columnList = "user_id, budget_month")
        }
)
public class BudgetAlertEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "budget_id", nullable = false)
    private UUID budgetId;

    @Column(name = "user_id", nullable = false, length = 100)
    private String userId;

    @Column(name = "budget_month", nullable = false)
    private LocalDate budgetMonth;

    @Column(name = "threshold_percent", nullable = false)
    private Integer thresholdPercent;

    @Column(name = "utilization_percent", nullable = false, precision = 14, scale = 2)
    private BigDecimal utilizationPercent;

    @Column(name = "spent_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal spentAmount;

    @Column(name = "limit_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal limitAmount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "triggered_at", nullable = false, updatable = false)
    private Instant triggeredAt;

    protected BudgetAlertEvent() {
        // Required by JPA
    }

    public BudgetAlertEvent(
            UUID budgetId,
            String userId,
            LocalDate budgetMonth,
            Integer thresholdPercent,
            BigDecimal utilizationPercent,
            BigDecimal spentAmount,
            BigDecimal limitAmount,
            String currency,
            Instant triggeredAt
    ) {
        this.budgetId = Objects.requireNonNull(budgetId, "budgetId must not be null");
        this.userId = Objects.requireNonNull(userId, "userId must not be null");
        this.budgetMonth = Objects.requireNonNull(budgetMonth, "budgetMonth must not be null").withDayOfMonth(1);
        this.thresholdPercent = Objects.requireNonNull(thresholdPercent, "thresholdPercent must not be null");
        this.utilizationPercent = MoneyConstants.normalizeAmount(
                Objects.requireNonNull(utilizationPercent, "utilizationPercent must not be null"));
        this.spentAmount = MoneyConstants.normalizeAmount(
                Objects.requireNonNull(spentAmount, "spentAmount must not be null"));
        this.limitAmount = MoneyConstants.normalizeAmount(
                Objects.requireNonNull(limitAmount, "limitAmount must not be null"));
        this.currency = MoneyConstants.normalizeCurrency(currency);
        this.triggeredAt = Objects.requireNonNull(triggeredAt, "triggeredAt must not be null");
    }

    @PrePersist
    void onCreate() {
        this.budgetMonth = this.budgetMonth.withDayOfMonth(1);
        this.currency = MoneyConstants.normalizeCurrency(this.currency);
        if (this.triggeredAt == null) {
            this.triggeredAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getBudgetId() {
        return budgetId;
    }

    public String getUserId() {
        return userId;
    }

    public LocalDate getBudgetMonth() {
        return budgetMonth;
    }

    public Integer getThresholdPercent() {
        return thresholdPercent;
    }

    public BigDecimal getUtilizationPercent() {
        return utilizationPercent;
    }

    public BigDecimal getSpentAmount() {
        return spentAmount;
    }

    public BigDecimal getLimitAmount() {
        return limitAmount;
    }

    public String getCurrency() {
        return currency;
    }

    public Instant getTriggeredAt() {
        return triggeredAt;
    }
}
