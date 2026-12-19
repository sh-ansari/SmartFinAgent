package com.smartfinagent.dto;

import com.smartfinagent.entity.ConfirmationOperationType;
import com.smartfinagent.entity.ConfirmationStatus;
import java.time.Instant;
import java.util.UUID;

public record ConfirmationExecutionResponse(
        UUID confirmationId,
        ConfirmationOperationType operationType,
        UUID transactionId,
        ConfirmationStatus status,
        Instant executedAt,
        String message
) {
}
