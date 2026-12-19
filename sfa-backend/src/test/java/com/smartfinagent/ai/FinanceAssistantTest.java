package com.smartfinagent.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartfinagent.ai.tools.AnalyticsTools;
import com.smartfinagent.ai.tools.AuthenticatedUserContext;
import com.smartfinagent.ai.tools.BudgetTools;
import com.smartfinagent.ai.tools.ExpenseTools;
import com.smartfinagent.dto.ChatReplyResponse;
import com.smartfinagent.dto.ChatRequest;
import com.smartfinagent.dto.ErrorResponse;
import com.smartfinagent.exception.AiServiceException;
import com.smartfinagent.exception.GlobalExceptionHandler;
import com.smartfinagent.service.AnalyticsService;
import com.smartfinagent.service.BudgetService;
import com.smartfinagent.service.ConfirmationService;
import com.smartfinagent.service.ExpenseService;
import com.smartfinagent.util.MoneyConstants;
import java.lang.reflect.Constructor;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

class FinanceAssistantTest {

    private static final String USER_ID = "auth-user-42";
    // 2026-12-19T18:45:00Z -> 2026-12-20T00:15:00+05:30 in Asia/Kolkata
    private static final Instant FIXED_INSTANT = Instant.parse("2026-12-19T18:45:00Z");
    private static final String CONFIGURED_MODEL = "gemini-3.5-flash-lite";

    private ChatModel chatModel;
    private FinanceAssistant financeAssistant;

    @BeforeEach
    void setUp() {
        chatModel = mock(ChatModel.class);
        ChatClientConfig config = new ChatClientConfig();
        ChatClient chatClient = config.financeChatClient(ChatClient.builder(chatModel));
        ExpenseTools expenseTools = new ExpenseTools(mock(ExpenseService.class), mock(ConfirmationService.class));
        AnalyticsTools analyticsTools = new AnalyticsTools(mock(AnalyticsService.class));
        BudgetTools budgetTools = new BudgetTools(mock(BudgetService.class));
        Clock fixedClock = Clock.fixed(FIXED_INSTANT, MoneyConstants.DEFAULT_ZONE_ID);
        financeAssistant = new FinanceAssistant(
                chatClient, expenseTools, analyticsTools, budgetTools, fixedClock, CONFIGURED_MODEL, 2000);
    }

    @Test
    void chat_registersNineToolsWithServerUserContextAndIstReferenceDate() {
        ChatResponseMetadata metadata = ChatResponseMetadata.builder()
                .model("gemini-3.5-flash-lite")
                .usage(new DefaultUsage(120, 45, 165))
                .build();
        ChatResponse modelResponse = new ChatResponse(
                List.of(new Generation(new AssistantMessage("  Try the 50/30/20 budgeting rule.  "))),
                metadata
        );
        when(chatModel.call(any(Prompt.class))).thenReturn(modelResponse);

        ChatReplyResponse reply = financeAssistant.chat(
                USER_ID, new ChatRequest("  How should I start budgeting in INR?  "));

        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(promptCaptor.capture());
        Prompt sentPrompt = promptCaptor.getValue();

        assertThat(sentPrompt.getSystemMessage().getText())
                .contains(FinanceSystemPrompt.SYSTEM_PROMPT)
                .contains("Current reference date (Asia/Kolkata): 2026-12-20");
        assertThat(sentPrompt.getUserMessage().getText())
                .isEqualTo("How should I start budgeting in INR?");

        assertThat(sentPrompt.getOptions()).isInstanceOf(ToolCallingChatOptions.class);
        ToolCallingChatOptions toolOptions = (ToolCallingChatOptions) sentPrompt.getOptions();
        assertThat(toolOptions.getToolContext())
                .containsEntry(AuthenticatedUserContext.USER_ID_KEY, USER_ID);
        assertThat(toolOptions.getToolCallbacks())
                .extracting(ToolCallback::getToolDefinition)
                .extracting(def -> def.name())
                .containsExactlyInAnyOrder(
                        "addExpense", "getExpenses", "requestExpenseDeletion",
                        "getMonthlySummary", "getTopCategories",
                        "createBudget", "getBudgets", "updateBudget",
                        "getBudgetUtilization", "checkBudgetAlerts"
                );

        assertThat(reply.reply()).isEqualTo("Try the 50/30/20 budgeting rule.");
        assertThat(reply.model()).isEqualTo("gemini-3.5-flash-lite");
        assertThat(reply.timestamp()).isEqualTo(FIXED_INSTANT);
    }

    @Test
    void chat_fallsBackToConfiguredModelWhenMetadataModelIsMissing() {
        ChatResponse modelResponse = new ChatResponse(
                List.of(new Generation(new AssistantMessage("Recorded your expense.")))
        );
        when(chatModel.call(any(Prompt.class))).thenReturn(modelResponse);

        ChatReplyResponse reply = financeAssistant.chat(USER_ID, new ChatRequest("I spent 500 on Swiggy"));

        assertThat(reply.model()).isEqualTo(CONFIGURED_MODEL);
        assertThat(reply.reply()).isEqualTo("Recorded your expense.");
    }

    @Test
    void chat_rejectsBlankUserIdAndInvalidMessagesWithoutCallingModel() {
        assertThatThrownBy(() -> financeAssistant.chat("   ", new ChatRequest("Hello")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("user identity");

        assertThatThrownBy(() -> financeAssistant.chat(USER_ID, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("blank");

        assertThatThrownBy(() -> financeAssistant.chat(USER_ID, new ChatRequest("   ")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("blank");

        String oversized = "a".repeat(2001);
        assertThatThrownBy(() -> financeAssistant.chat(USER_ID, new ChatRequest(oversized)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("2000");

        verify(chatModel, never()).call(any(Prompt.class));
    }

    @Test
    void chat_masksProviderErrorsAndNeverLeaksSecrets() {
        when(chatModel.call(any(Prompt.class)))
                .thenThrow(new TransientAiException("429 quota exceeded key=FAKE-SECRET-KEY-123"));

        assertThatThrownBy(() -> financeAssistant.chat(USER_ID, new ChatRequest("Hello")))
                .isInstanceOf(AiServiceException.class)
                .hasMessage("The AI assistant is temporarily unavailable. Please try again later.")
                .hasMessageNotContaining("FAKE-SECRET-KEY-123");

        when(chatModel.call(any(Prompt.class)))
                .thenThrow(new NonTransientAiException("401 invalid api key FAKE-SECRET-KEY-456"));

        assertThatThrownBy(() -> financeAssistant.chat(USER_ID, new ChatRequest("Hello")))
                .isInstanceOf(AiServiceException.class)
                .hasMessage("The AI assistant could not process your request right now.")
                .hasMessageNotContaining("FAKE-SECRET-KEY-456");

        when(chatModel.call(any(Prompt.class)))
                .thenThrow(new IllegalStateException("internal url ?key=FAKE-SECRET-KEY-789"));

        assertThatThrownBy(() -> financeAssistant.chat(USER_ID, new ChatRequest("Hello")))
                .isInstanceOf(AiServiceException.class)
                .hasMessage("The AI assistant is temporarily unavailable. Please try again later.")
                .hasMessageNotContaining("FAKE-SECRET-KEY-789");
    }

    @Test
    void chat_rejectsNullOrEmptyModelResponse() {
        when(chatModel.call(any(Prompt.class))).thenReturn(null);
        assertThatThrownBy(() -> financeAssistant.chat(USER_ID, new ChatRequest("Hello")))
                .isInstanceOf(AiServiceException.class)
                .hasMessageContaining("empty response");

        when(chatModel.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of()));
        assertThatThrownBy(() -> financeAssistant.chat(USER_ID, new ChatRequest("Hello")))
                .isInstanceOf(AiServiceException.class)
                .hasMessageContaining("empty response");

        ChatResponse blankResponse = new ChatResponse(List.of(new Generation(new AssistantMessage("   "))));
        when(chatModel.call(any(Prompt.class))).thenReturn(blankResponse);
        assertThatThrownBy(() -> financeAssistant.chat(USER_ID, new ChatRequest("Hello")))
                .isInstanceOf(AiServiceException.class)
                .hasMessageContaining("empty response");
    }

    @Test
    void financeAssistant_hasNoDatabaseRepositoryOrServiceDependencies() {
        Constructor<?>[] constructors = FinanceAssistant.class.getDeclaredConstructors();
        assertThat(constructors).hasSize(1);
        List<String> paramTypeNames = Arrays.stream(constructors[0].getParameterTypes())
                .map(Class::getName)
                .toList();

        assertThat(paramTypeNames)
                .noneMatch(name -> name.contains("repository")
                        || name.contains("DataSource")
                        || name.contains("EntityManager")
                        || name.contains("ExpenseService")
                        || name.contains("AnalyticsService")
                        || name.contains("BudgetService")
                        || name.contains("ConfirmationService"));
    }

    @Test
    void globalExceptionHandler_mapsAiServiceExceptionTo503() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/chat");

        ResponseEntity<ErrorResponse> response = handler.handleAiServiceError(
                new AiServiceException("The AI assistant is temporarily unavailable. Please try again later."),
                request
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(503);
        assertThat(response.getBody().path()).isEqualTo("/api/chat");
        assertThat(response.getBody().message())
                .isEqualTo("The AI assistant is temporarily unavailable. Please try again later.");
    }
}
