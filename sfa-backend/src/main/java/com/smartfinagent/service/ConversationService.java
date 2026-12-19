package com.smartfinagent.service;

import com.smartfinagent.entity.Conversation;
import com.smartfinagent.exception.InvalidExpenseException;
import com.smartfinagent.exception.ResourceNotFoundException;
import com.smartfinagent.repository.ConversationRepository;
import com.smartfinagent.util.MoneyConstants;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConversationService {

    private static final int MAX_TITLE_LENGTH = 120;

    private final ConversationRepository conversationRepository;
    private final Clock clock;

    public ConversationService(ConversationRepository conversationRepository, Clock clock) {
        this.conversationRepository = conversationRepository;
        this.clock = clock;
    }

    @Transactional
    public Conversation resolveOrCreate(String userId, UUID conversationId, String initialMessage) {
        String scopedUser = MoneyConstants.normalizeOptionalText(userId);
        if (scopedUser == null) {
            throw new InvalidExpenseException("User scope is required");
        }
        Instant now = Instant.now(clock);
        if (conversationId != null) {
            Conversation existing = conversationRepository.findByIdAndUserId(conversationId, scopedUser)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Conversation not found for id: " + conversationId));
            existing.touch(now);
            return conversationRepository.save(existing);
        }
        String title = buildTitle(initialMessage);
        return conversationRepository.save(new Conversation(scopedUser, title, now));
    }

    @Transactional(readOnly = true)
    public List<Conversation> listUserConversations(String userId) {
        String scopedUser = MoneyConstants.normalizeOptionalText(userId);
        if (scopedUser == null) {
            throw new InvalidExpenseException("User scope is required");
        }
        return conversationRepository.findByUserIdOrderByUpdatedAtDesc(scopedUser);
    }

    private String buildTitle(String message) {
        String normalized = MoneyConstants.normalizeOptionalText(message);
        if (normalized == null) {
            return "New conversation";
        }
        return normalized.length() <= MAX_TITLE_LENGTH
                ? normalized
                : normalized.substring(0, MAX_TITLE_LENGTH);
    }
}
