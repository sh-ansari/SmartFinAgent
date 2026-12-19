package com.smartfinagent.controller;

import com.smartfinagent.ai.FinanceAssistant;
import com.smartfinagent.dto.ChatReplyResponse;
import com.smartfinagent.dto.ChatRequest;
import com.smartfinagent.dto.ConversationChatRequest;
import com.smartfinagent.dto.ConversationChatResponse;
import com.smartfinagent.entity.Conversation;
import com.smartfinagent.security.CurrentUserProvider;
import com.smartfinagent.service.ConversationService;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/chat")
@ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = "google-genai", matchIfMissing = true)
public class ChatController {

    private final FinanceAssistant financeAssistant;
    private final ConversationService conversationService;
    private final CurrentUserProvider currentUserProvider;

    public ChatController(
            FinanceAssistant financeAssistant,
            ConversationService conversationService,
            CurrentUserProvider currentUserProvider
    ) {
        this.financeAssistant = financeAssistant;
        this.conversationService = conversationService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping
    public ResponseEntity<ConversationChatResponse> chat(@Valid @RequestBody ConversationChatRequest request) {
        String userId = currentUserProvider.getCurrentUserId();
        Conversation conversation = conversationService.resolveOrCreate(
                userId, request.conversationId(), request.message());
        ChatReplyResponse reply = financeAssistant.chat(userId, new ChatRequest(request.message()));
        return ResponseEntity.ok(new ConversationChatResponse(
                conversation.getId(),
                reply.reply(),
                reply.model(),
                reply.timestamp()
        ));
    }
}
