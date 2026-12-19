package com.smartfinagent.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.smartfinagent.entity.Conversation;
import com.smartfinagent.exception.ResourceNotFoundException;
import com.smartfinagent.repository.ConversationRepository;
import com.smartfinagent.util.MoneyConstants;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ConversationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-20T00:00:00Z");

    @Mock
    private ConversationRepository conversationRepository;

    private ConversationService conversationService;

    @BeforeEach
    void setUp() {
        conversationService = new ConversationService(
                conversationRepository, Clock.fixed(NOW, MoneyConstants.DEFAULT_ZONE_ID));
    }

    @Test
    void resolveOrCreate_createsTruncatedTitleAndEnforcesUserOwnership() {
        when(conversationRepository.save(any(Conversation.class))).thenAnswer(inv -> inv.getArgument(0));

        Conversation created = conversationService.resolveOrCreate("user-a", null, "x".repeat(150));
        assertThat(created.getUserId()).isEqualTo("user-a");
        assertThat(created.getTitle()).hasSize(120);

        UUID otherUsersConversation = UUID.randomUUID();
        when(conversationRepository.findByIdAndUserId(otherUsersConversation, "user-b"))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> conversationService.resolveOrCreate("user-b", otherUsersConversation, "hi"))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
