package com.smartfinagent.repository;

import com.smartfinagent.entity.Confirmation;
import com.smartfinagent.entity.ConfirmationOperationType;
import com.smartfinagent.entity.ConfirmationStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ConfirmationRepository extends JpaRepository<Confirmation, UUID> {

    Optional<Confirmation> findByIdAndUserId(UUID id, String userId);

    List<Confirmation> findByUserIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
            String userId,
            ConfirmationStatus status,
            Instant now
    );

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Confirmation c
               SET c.status = com.smartfinagent.entity.ConfirmationStatus.CONSUMED,
                   c.confirmedAt = :now,
                   c.consumedAt = :now,
                   c.version = c.version + 1
             WHERE c.id = :id
               AND c.userId = :userId
               AND c.operationType = :operationType
               AND c.status = com.smartfinagent.entity.ConfirmationStatus.PENDING
               AND c.expiresAt > :now
               AND c.tokenHash = :tokenHash
            """)
    int consumePendingConfirmation(
            @Param("id") UUID id,
            @Param("userId") String userId,
            @Param("operationType") ConfirmationOperationType operationType,
            @Param("tokenHash") String tokenHash,
            @Param("now") Instant now
    );

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Confirmation c
               SET c.status = com.smartfinagent.entity.ConfirmationStatus.CANCELLED,
                   c.version = c.version + 1
             WHERE c.id = :id
               AND c.userId = :userId
               AND c.status = com.smartfinagent.entity.ConfirmationStatus.PENDING
            """)
    int cancelPendingConfirmation(
            @Param("id") UUID id,
            @Param("userId") String userId
    );
}
