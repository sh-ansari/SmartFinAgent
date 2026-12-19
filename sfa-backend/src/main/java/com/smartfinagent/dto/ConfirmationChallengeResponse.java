package com.smartfinagent.dto;

import com.smartfinagent.entity.ConfirmationOperationType;
import com.smartfinagent.entity.ConfirmationStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * Full confirmation challenge returned to trusted server/UI callers.
 * Never expose confirmationToken to the LLM or logs.
 */
public record ConfirmationChallengeResponse(
        UUID confirmationId,
        String confirmationToken,
        ConfirmationOperationType operationType,
        UUID transactionId,
        String summary,
        ConfirmationStatus status,
        Instant expiresAt
) {
}
