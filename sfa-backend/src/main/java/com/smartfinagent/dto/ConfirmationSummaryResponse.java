package com.smartfinagent.dto;

import com.smartfinagent.entity.Confirmation;
import com.smartfinagent.entity.ConfirmationOperationType;
import com.smartfinagent.entity.ConfirmationStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * Safe confirmation metadata returned to the AI model or pending-list endpoints.
 * Deliberately excludes the raw confirmationToken so the LLM cannot self-confirm deletions.
 */
public record ConfirmationSummaryResponse(
        UUID confirmationId,
        ConfirmationOperationType operationType,
        UUID transactionId,
        String summary,
        ConfirmationStatus status,
        Instant expiresAt
) {
    public static ConfirmationSummaryResponse from(Confirmation confirmation) {
        return new ConfirmationSummaryResponse(
                confirmation.getId(),
                confirmation.getOperationType(),
                confirmation.getTransactionId(),
                confirmation.getTargetSummary(),
                confirmation.getStatus(),
                confirmation.getExpiresAt()
        );
    }

    public static ConfirmationSummaryResponse from(ConfirmationChallengeResponse challenge) {
        return new ConfirmationSummaryResponse(
                challenge.confirmationId(),
                challenge.operationType(),
                challenge.transactionId(),
                challenge.summary(),
                challenge.status(),
                challenge.expiresAt()
        );
    }
}
