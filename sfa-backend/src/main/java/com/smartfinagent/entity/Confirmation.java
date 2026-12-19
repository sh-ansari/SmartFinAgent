package com.smartfinagent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
        name = "confirmations",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_confirmations_token_hash", columnNames = {"token_hash"})
        },
        indexes = {
                @Index(name = "idx_confirmations_user_status", columnList = "user_id, status"),
                @Index(name = "idx_confirmations_expires_at", columnList = "expires_at")
        }
)
public class Confirmation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, length = 100)
    private String userId;

    @Column(name = "transaction_id", nullable = false)
    private UUID transactionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "operation_type", nullable = false, length = 40)
    private ConfirmationOperationType operationType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ConfirmationStatus status;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "target_summary", nullable = false, length = 300)
    private String targetSummary;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected Confirmation() {
        // Required by JPA
    }

    public Confirmation(
            String userId,
            UUID transactionId,
            ConfirmationOperationType operationType,
            String tokenHash,
            String targetSummary,
            Instant createdAt,
            Instant expiresAt
    ) {
        this.userId = Objects.requireNonNull(userId, "userId must not be null");
        this.transactionId = Objects.requireNonNull(transactionId, "transactionId must not be null");
        this.operationType = Objects.requireNonNull(operationType, "operationType must not be null");
        this.tokenHash = Objects.requireNonNull(tokenHash, "tokenHash must not be null");
        this.targetSummary = Objects.requireNonNull(targetSummary, "targetSummary must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt must not be null");
        this.status = ConfirmationStatus.PENDING;
    }

    @PrePersist
    void onCreate() {
        if (this.status == null) {
            this.status = ConfirmationStatus.PENDING;
        }
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public boolean isExpired(Instant now) {
        return !expiresAt.isAfter(now);
    }

    public UUID getId() {
        return id;
    }

    public String getUserId() {
        return userId;
    }

    public UUID getTransactionId() {
        return transactionId;
    }

    public ConfirmationOperationType getOperationType() {
        return operationType;
    }

    public ConfirmationStatus getStatus() {
        return status;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public String getTargetSummary() {
        return targetSummary;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public Instant getConsumedAt() {
        return consumedAt;
    }

    public Long getVersion() {
        return version;
    }
}
