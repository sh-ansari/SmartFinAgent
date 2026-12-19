package com.smartfinagent.dto;

import jakarta.validation.constraints.NotBlank;

public record ConfirmOperationRequest(
        @NotBlank(message = "Confirmation token is required")
        String confirmationToken
) {
}
