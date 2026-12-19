package com.smartfinagent.dto;

import java.time.Instant;
import java.util.UUID;

public record ConversationChatResponse(
        UUID conversationId,
        String reply,
        String model,
        Instant timestamp
) {
}
