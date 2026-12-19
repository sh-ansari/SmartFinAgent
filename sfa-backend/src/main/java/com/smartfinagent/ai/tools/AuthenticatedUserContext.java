package com.smartfinagent.ai.tools;

import com.smartfinagent.util.MoneyConstants;
import org.springframework.ai.chat.model.ToolContext;

public final class AuthenticatedUserContext {

    public static final String USER_ID_KEY = "authenticatedUserId";

    private AuthenticatedUserContext() {
    }

    public static String requireUserId(ToolContext toolContext) {
        if (toolContext == null || toolContext.getContext() == null) {
            throw new IllegalStateException("Authenticated user context is required for tool execution");
        }
        Object rawUserId = toolContext.getContext().get(USER_ID_KEY);
        if (!(rawUserId instanceof String userId)) {
            throw new IllegalStateException("Authenticated user identity is missing from tool context");
        }
        String trimmed = MoneyConstants.normalizeOptionalText(userId);
        if (trimmed == null) {
            throw new IllegalStateException("Authenticated user identity must not be blank");
        }
        return trimmed;
    }
}
