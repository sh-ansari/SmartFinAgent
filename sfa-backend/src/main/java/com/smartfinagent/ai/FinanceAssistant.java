package com.smartfinagent.ai;

import com.smartfinagent.ai.tools.AnalyticsTools;
import com.smartfinagent.ai.tools.AuthenticatedUserContext;
import com.smartfinagent.ai.tools.BudgetTools;
import com.smartfinagent.ai.tools.ExpenseTools;
import com.smartfinagent.dto.ChatReplyResponse;
import com.smartfinagent.dto.ChatRequest;
import com.smartfinagent.exception.AiServiceException;
import com.smartfinagent.util.MoneyConstants;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = "google-genai", matchIfMissing = true)
public class FinanceAssistant {

    private static final Logger log = LoggerFactory.getLogger(FinanceAssistant.class);

    private static final String PROVIDER_UNAVAILABLE_MESSAGE =
            "The AI assistant is temporarily unavailable. Please try again later.";
    private static final String PROVIDER_REQUEST_FAILED_MESSAGE =
            "The AI assistant could not process your request right now.";
    private static final String EMPTY_RESPONSE_MESSAGE =
            "The AI assistant returned an empty response. Please try rephrasing your question.";

    private final ChatClient chatClient;
    private final ToolCallback[] toolCallbacks;
    private final Clock clock;
    private final String configuredModel;
    private final int maxMessageLength;

    public FinanceAssistant(
            ChatClient chatClient,
            ExpenseTools expenseTools,
            AnalyticsTools analyticsTools,
            BudgetTools budgetTools,
            Clock clock,
            @Value("${spring.ai.google.genai.chat.options.model:gemini-3.5-flash-lite}") String configuredModel,
            @Value("${app.ai.max-message-length:2000}") int maxMessageLength
    ) {
        this.chatClient = chatClient;
        this.toolCallbacks = ToolCallbacks.from(expenseTools, analyticsTools, budgetTools);
        this.clock = clock;
        this.configuredModel = configuredModel;
        this.maxMessageLength = maxMessageLength;
    }

    public ChatReplyResponse chat(String authenticatedUserId, ChatRequest request) {
        String scopedUserId = MoneyConstants.normalizeOptionalText(authenticatedUserId);
        if (scopedUserId == null) {
            throw new IllegalArgumentException("Authenticated user identity must not be blank");
        }
        if (request == null || request.message() == null || request.message().isBlank()) {
            throw new IllegalArgumentException("Chat message must not be blank");
        }
        String sanitizedMessage = request.message().trim();
        if (sanitizedMessage.length() > maxMessageLength) {
            throw new IllegalArgumentException("Chat message must not exceed " + maxMessageLength + " characters");
        }

        String systemPrompt = FinanceSystemPrompt.withCurrentDate(LocalDate.now(clock));
        long startNanos = System.nanoTime();
        ChatResponse response;
        try {
            response = chatClient.prompt()
                    .system(systemPrompt)
                    .user(sanitizedMessage)
                    .toolCallbacks(toolCallbacks)
                    .toolContext(Map.of(AuthenticatedUserContext.USER_ID_KEY, scopedUserId))
                    .call()
                    .chatResponse();
        } catch (TransientAiException ex) {
            logSafeFailure("Transient AI provider failure", ex, startNanos);
            throw new AiServiceException(PROVIDER_UNAVAILABLE_MESSAGE, ex);
        } catch (NonTransientAiException ex) {
            logSafeFailure("Non-transient AI provider failure", ex, startNanos);
            throw new AiServiceException(PROVIDER_REQUEST_FAILED_MESSAGE, ex);
        } catch (RuntimeException ex) {
            logSafeFailure("Unexpected AI client failure", ex, startNanos);
            throw new AiServiceException(PROVIDER_UNAVAILABLE_MESSAGE, ex);
        }

        String reply = extractReply(response);
        String model = extractModel(response);
        logUsageMetadata(model, response != null ? response.getMetadata() : null, startNanos);

        return new ChatReplyResponse(reply, model, Instant.now(clock));
    }

    private String extractReply(ChatResponse response) {
        if (response == null) {
            throw new AiServiceException(EMPTY_RESPONSE_MESSAGE);
        }
        Generation result = response.getResult();
        if (result == null || result.getOutput() == null) {
            throw new AiServiceException(EMPTY_RESPONSE_MESSAGE);
        }
        String text = result.getOutput().getText();
        if (text == null || text.isBlank()) {
            throw new AiServiceException(EMPTY_RESPONSE_MESSAGE);
        }
        return text.trim();
    }

    private String extractModel(ChatResponse response) {
        if (response != null && response.getMetadata() != null) {
            String metadataModel = response.getMetadata().getModel();
            if (metadataModel != null && !metadataModel.isBlank()) {
                return metadataModel;
            }
        }
        return configuredModel;
    }

    private void logUsageMetadata(String model, ChatResponseMetadata metadata, long startNanos) {
        long latencyMs = (System.nanoTime() - startNanos) / 1_000_000L;
        if (metadata != null && metadata.getUsage() != null) {
            Usage usage = metadata.getUsage();
            log.info(
                    "AI chat completed: model={}, latencyMs={}, promptTokens={}, completionTokens={}, totalTokens={}",
                    model,
                    latencyMs,
                    usage.getPromptTokens(),
                    usage.getCompletionTokens(),
                    usage.getTotalTokens()
            );
        } else {
            log.info("AI chat completed: model={}, latencyMs={}", model, latencyMs);
        }
    }

    private void logSafeFailure(String category, RuntimeException ex, long startNanos) {
        long latencyMs = (System.nanoTime() - startNanos) / 1_000_000L;
        // Log only exception class and latency to avoid leaking credentials, URLs, prompts, or user IDs.
        log.warn("{}: type={}, latencyMs={}", category, ex.getClass().getSimpleName(), latencyMs);
    }
}
