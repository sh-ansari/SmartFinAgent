package com.smartfinagent.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartfinagent.ai.FinanceAssistant;
import com.smartfinagent.dto.ChatReplyResponse;
import com.smartfinagent.dto.ChatRequest;
import com.smartfinagent.entity.Conversation;
import com.smartfinagent.exception.AiServiceException;
import com.smartfinagent.exception.ResourceNotFoundException;
import com.smartfinagent.security.CurrentUserProvider;
import com.smartfinagent.security.RateLimiterService;
import com.smartfinagent.security.SecurityConfig;
import com.smartfinagent.service.ConversationService;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ChatController.class)
@Import({SecurityConfig.class, CurrentUserProvider.class, RateLimiterService.class})
@TestPropertySource(properties = {
        "spring.ai.model.chat=google-genai",
        "app.security.jwt.allow-ephemeral-secret=true",
        "app.security.jwt.issuer=smartfinagent",
        "app.security.jwt.access-token-minutes=15",
        "app.security.jwt.refresh-token-days=7",
        "app.security.rate-limit.chat-per-minute=100"
})
class ChatControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FinanceAssistant financeAssistant;

    @MockitoBean
    private ConversationService conversationService;

    @MockitoBean
    private Clock clock;

    @Test
    void chat_requiresAuthAndReturnsReplyForAuthenticatedUser() throws Exception {
        when(clock.instant()).thenReturn(Instant.parse("2026-12-20T00:00:00Z"));
        when(clock.getZone()).thenReturn(java.time.ZoneOffset.UTC);

        // Unauthenticated -> 401
        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Hello\"}"))
                .andExpect(status().isUnauthorized());

        Conversation conversation = new Conversation("user-1", "Hello", Instant.parse("2026-12-20T00:00:00Z"));
        when(conversationService.resolveOrCreate(eq("user-1"), eq(null), eq("How much did I spend?")))
                .thenReturn(conversation);
        when(financeAssistant.chat(eq("user-1"), any(ChatRequest.class)))
                .thenReturn(new ChatReplyResponse("You spent ₹500.00.", "gemini-3.5-flash-lite",
                        Instant.parse("2026-12-20T00:00:00Z")));

        mockMvc.perform(post("/api/chat")
                        .with(jwt().jwt(j -> j.subject("user-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"How much did I spend?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply").value("You spent ₹500.00."))
                .andExpect(jsonPath("$.model").value("gemini-3.5-flash-lite"));
    }

    @Test
    void chat_mapsForeignConversationTo404AndProviderErrorTo503() throws Exception {
        when(clock.instant()).thenReturn(Instant.parse("2026-12-20T00:00:00Z"));
        when(clock.getZone()).thenReturn(java.time.ZoneOffset.UTC);

        UUID foreignId = UUID.randomUUID();
        when(conversationService.resolveOrCreate(eq("user-2"), eq(foreignId), eq("Hi")))
                .thenThrow(new ResourceNotFoundException("Conversation not found for id: " + foreignId));

        mockMvc.perform(post("/api/chat")
                        .with(jwt().jwt(j -> j.subject("user-2"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Hi\",\"conversationId\":\"" + foreignId + "\"}"))
                .andExpect(status().isNotFound());

        when(conversationService.resolveOrCreate(eq("user-2"), eq(null), eq("Hi")))
                .thenReturn(new Conversation("user-2", "Hi", Instant.parse("2026-12-20T00:00:00Z")));
        when(financeAssistant.chat(eq("user-2"), any(ChatRequest.class)))
                .thenThrow(new AiServiceException("The AI assistant is temporarily unavailable. Please try again later."));

        mockMvc.perform(post("/api/chat")
                        .with(jwt().jwt(j -> j.subject("user-2"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Hi\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));
    }
}
