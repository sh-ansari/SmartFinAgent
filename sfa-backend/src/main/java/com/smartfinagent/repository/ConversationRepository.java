package com.smartfinagent.repository;

import com.smartfinagent.entity.Conversation;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

    Optional<Conversation> findByIdAndUserId(UUID id, String userId);

    List<Conversation> findByUserIdOrderByUpdatedAtDesc(String userId);
}
