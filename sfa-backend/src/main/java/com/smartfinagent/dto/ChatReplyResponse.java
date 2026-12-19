package com.smartfinagent.dto;

import java.time.Instant;

public record ChatReplyResponse(
        String reply,
        String model,
        Instant timestamp
) {
}
