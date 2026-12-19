package com.smartfinagent.service;

import com.smartfinagent.dto.ConfirmationChallengeResponse;
import com.smartfinagent.dto.ConfirmationExecutionResponse;
import com.smartfinagent.dto.ConfirmationSummaryResponse;
import com.smartfinagent.entity.Confirmation;
import com.smartfinagent.entity.ConfirmationOperationType;
import com.smartfinagent.entity.ConfirmationStatus;
import com.smartfinagent.entity.Expense;
import com.smartfinagent.exception.ConfirmationException;
import com.smartfinagent.exception.InvalidExpenseException;
import com.smartfinagent.exception.ResourceNotFoundException;
import com.smartfinagent.repository.ConfirmationRepository;
import com.smartfinagent.repository.ExpenseRepository;
import com.smartfinagent.util.MoneyConstants;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConfirmationService {

    private static final int TOKEN_BYTE_LENGTH = 32;
    private static final int MAX_SUMMARY_LENGTH = 300;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Base64.Encoder BASE64_URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final HexFormat HEX_FORMAT = HexFormat.of();

    private final ConfirmationRepository confirmationRepository;
    private final ExpenseRepository expenseRepository;
    private final Clock clock;
    private final Duration confirmationTtl;

    public ConfirmationService(
            ConfirmationRepository confirmationRepository,
            ExpenseRepository expenseRepository,
            Clock clock,
            @Value("${app.confirmation.ttl-seconds:300}") long ttlSeconds
    ) {
        if (ttlSeconds <= 0) {
            throw new IllegalArgumentException("app.confirmation.ttl-seconds must be positive");
        }
        this.confirmationRepository = confirmationRepository;
        this.expenseRepository = expenseRepository;
        this.clock = clock;
        this.confirmationTtl = Duration.ofSeconds(ttlSeconds);
    }

    @Transactional
    public ConfirmationChallengeResponse requestExpenseDeletion(String userId, UUID expenseId) {
        String scopedUser = requireUserId(userId);
        UUID targetId = requireId(expenseId, "Expense ID is required");

        Expense expense = expenseRepository.findByIdAndUserId(targetId, scopedUser)
                .orElseThrow(() -> new ResourceNotFoundException("Expense not found for id: " + targetId));

        String rawToken = generateOpaqueToken();
        String tokenHash = sha256Hex(rawToken);
        Instant now = Instant.now(clock);
        Instant expiresAt = now.plus(confirmationTtl);
        String summary = buildExpenseSummary(expense);

        Confirmation saved = confirmationRepository.save(new Confirmation(
                scopedUser,
                expense.getId(),
                ConfirmationOperationType.DELETE_EXPENSE,
                tokenHash,
                summary,
                now,
                expiresAt
        ));

        return new ConfirmationChallengeResponse(
                saved.getId(),
                rawToken,
                saved.getOperationType(),
                saved.getTransactionId(),
                saved.getTargetSummary(),
                saved.getStatus(),
                saved.getExpiresAt()
        );
    }

    @Transactional
    public ConfirmationExecutionResponse confirmExpenseDeletion(
            String userId,
            UUID confirmationId,
            String confirmationToken
    ) {
        String scopedUser = requireUserId(userId);
        UUID targetConfirmationId = requireId(confirmationId, "Confirmation ID is required");
        String trimmedToken = MoneyConstants.normalizeOptionalText(confirmationToken);
        if (trimmedToken == null) {
            throw new ConfirmationException("Confirmation token is required");
        }

        Instant now = Instant.now(clock);
        String providedHash = sha256Hex(trimmedToken);

        int consumed = confirmationRepository.consumePendingConfirmation(
                targetConfirmationId,
                scopedUser,
                ConfirmationOperationType.DELETE_EXPENSE,
                providedHash,
                now
        );

        if (consumed != 1) {
            throw describeConsumptionFailure(
                    scopedUser, targetConfirmationId, ConfirmationOperationType.DELETE_EXPENSE, providedHash, now);
        }

        Confirmation confirmation = confirmationRepository.findByIdAndUserId(targetConfirmationId, scopedUser)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Confirmation not found for id: " + targetConfirmationId));

        // Re-verify ownership at execution time inside the same transaction so any failure rolls back consumption.
        Expense expense = expenseRepository.findByIdAndUserId(confirmation.getTransactionId(), scopedUser)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Expense not found for id: " + confirmation.getTransactionId()));

        expenseRepository.delete(expense);

        return new ConfirmationExecutionResponse(
                confirmation.getId(),
                confirmation.getOperationType(),
                expense.getId(),
                ConfirmationStatus.CONSUMED,
                now,
                "Expense deleted successfully after verified confirmation."
        );
    }

    @Transactional
    public ConfirmationSummaryResponse cancelConfirmation(String userId, UUID confirmationId) {
        String scopedUser = requireUserId(userId);
        UUID targetConfirmationId = requireId(confirmationId, "Confirmation ID is required");

        int cancelled = confirmationRepository.cancelPendingConfirmation(targetConfirmationId, scopedUser);
        if (cancelled != 1) {
            Confirmation existing = confirmationRepository.findByIdAndUserId(targetConfirmationId, scopedUser)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Confirmation not found for id: " + targetConfirmationId));
            throw new ConfirmationException("Confirmation cannot be cancelled in status: " + existing.getStatus());
        }

        Confirmation updated = confirmationRepository.findByIdAndUserId(targetConfirmationId, scopedUser)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Confirmation not found for id: " + targetConfirmationId));
        return ConfirmationSummaryResponse.from(updated);
    }

    @Transactional(readOnly = true)
    public List<ConfirmationSummaryResponse> getPendingConfirmations(String userId) {
        String scopedUser = requireUserId(userId);
        Instant now = Instant.now(clock);
        return confirmationRepository
                .findByUserIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
                        scopedUser, ConfirmationStatus.PENDING, now)
                .stream()
                .map(ConfirmationSummaryResponse::from)
                .toList();
    }

    static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HEX_FORMAT.formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", ex);
        }
    }

    private RuntimeException describeConsumptionFailure(
            String userId,
            UUID confirmationId,
            ConfirmationOperationType expectedType,
            String providedHash,
            Instant now
    ) {
        Confirmation existing = confirmationRepository.findByIdAndUserId(confirmationId, userId).orElse(null);
        if (existing == null) {
            return new ResourceNotFoundException("Confirmation not found for id: " + confirmationId);
        }
        if (existing.getOperationType() != expectedType) {
            return new ConfirmationException("Confirmation does not match the requested operation");
        }
        if (existing.getStatus() == ConfirmationStatus.CONSUMED) {
            return new ConfirmationException("Confirmation has already been used");
        }
        if (existing.getStatus() == ConfirmationStatus.CANCELLED) {
            return new ConfirmationException("Confirmation has been cancelled");
        }
        if (existing.getStatus() == ConfirmationStatus.EXPIRED || existing.isExpired(now)) {
            return new ConfirmationException("Confirmation has expired");
        }
        boolean hashMatches = MessageDigest.isEqual(
                existing.getTokenHash().getBytes(StandardCharsets.UTF_8),
                providedHash.getBytes(StandardCharsets.UTF_8)
        );
        if (!hashMatches) {
            return new ConfirmationException("Invalid confirmation token");
        }
        return new ConfirmationException("Confirmation could not be processed");
    }

    private String buildExpenseSummary(Expense expense) {
        String merchant = expense.getMerchant() != null ? expense.getMerchant() : "Unknown merchant";
        String summary = "Delete expense: "
                + expense.getCurrency() + " " + expense.getAmount().toPlainString()
                + " | " + merchant
                + " | " + expense.getCategory().name()
                + " | " + expense.getExpenseDate();
        return summary.length() <= MAX_SUMMARY_LENGTH ? summary : summary.substring(0, MAX_SUMMARY_LENGTH);
    }

    private String generateOpaqueToken() {
        byte[] bytes = new byte[TOKEN_BYTE_LENGTH];
        SECURE_RANDOM.nextBytes(bytes);
        return BASE64_URL_ENCODER.encodeToString(bytes);
    }

    private String requireUserId(String userId) {
        String trimmed = MoneyConstants.normalizeOptionalText(userId);
        if (trimmed == null) {
            throw new InvalidExpenseException("User scope is required");
        }
        return trimmed;
    }

    private UUID requireId(UUID id, String message) {
        if (id == null) {
            throw new InvalidExpenseException(message);
        }
        return id;
    }
}
