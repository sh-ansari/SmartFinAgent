package com.smartfinagent.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.smartfinagent.entity.Confirmation;
import com.smartfinagent.entity.ConfirmationOperationType;
import com.smartfinagent.entity.ConfirmationStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class ConfirmationRepositoryTest {

    private static final String USER_A = "confirm-user-a";
    private static final String USER_B = "confirm-user-b";
    private static final Instant NOW = Instant.parse("2026-12-20T00:00:00Z");

    @Autowired
    private ConfirmationRepository confirmationRepository;

    @Test
    void consumePendingConfirmation_isAtomicAndRejectsReplayExpiryWrongUserTokenOrOperation() {
        String hash = "a".repeat(64);
        Confirmation saved = confirmationRepository.saveAndFlush(new Confirmation(
                USER_A, UUID.randomUUID(), ConfirmationOperationType.DELETE_EXPENSE,
                hash, "Delete expense INR 500", NOW, NOW.plusSeconds(300)));

        // Wrong user -> 0
        assertThat(confirmationRepository.consumePendingConfirmation(
                saved.getId(), USER_B, ConfirmationOperationType.DELETE_EXPENSE, hash, NOW))
                .isZero();
        // Wrong operation type -> 0
        assertThat(confirmationRepository.consumePendingConfirmation(
                saved.getId(), USER_A, ConfirmationOperationType.DELETE_BUDGET, hash, NOW))
                .isZero();
        // Wrong token hash -> 0
        assertThat(confirmationRepository.consumePendingConfirmation(
                saved.getId(), USER_A, ConfirmationOperationType.DELETE_EXPENSE, "b".repeat(64), NOW))
                .isZero();
        // Expired -> 0
        assertThat(confirmationRepository.consumePendingConfirmation(
                saved.getId(), USER_A, ConfirmationOperationType.DELETE_EXPENSE, hash, NOW.plusSeconds(300)))
                .isZero();

        // Valid consumption -> 1
        assertThat(confirmationRepository.consumePendingConfirmation(
                saved.getId(), USER_A, ConfirmationOperationType.DELETE_EXPENSE, hash, NOW.plusSeconds(10)))
                .isEqualTo(1);

        // Replay -> 0
        assertThat(confirmationRepository.consumePendingConfirmation(
                saved.getId(), USER_A, ConfirmationOperationType.DELETE_EXPENSE, hash, NOW.plusSeconds(11)))
                .isZero();

        Confirmation reloaded = confirmationRepository.findByIdAndUserId(saved.getId(), USER_A).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(ConfirmationStatus.CONSUMED);
        assertThat(reloaded.getConfirmedAt()).isEqualTo(NOW.plusSeconds(10));
        assertThat(reloaded.getConsumedAt()).isEqualTo(NOW.plusSeconds(10));
        assertThat(reloaded.getVersion()).isEqualTo(1L);
    }

    @Test
    void enforcesUniqueTokenHashAndFiltersPendingNonExpiredByUser() {
        String duplicateHash = "c".repeat(64);
        Confirmation active = confirmationRepository.saveAndFlush(new Confirmation(
                USER_A, UUID.randomUUID(), ConfirmationOperationType.DELETE_EXPENSE,
                duplicateHash, "Active", NOW, NOW.plusSeconds(300)));
        confirmationRepository.saveAndFlush(new Confirmation(
                USER_A, UUID.randomUUID(), ConfirmationOperationType.DELETE_EXPENSE,
                "d".repeat(64), "Expired", NOW.minusSeconds(600), NOW.minusSeconds(1)));
        confirmationRepository.saveAndFlush(new Confirmation(
                USER_B, UUID.randomUUID(), ConfirmationOperationType.DELETE_EXPENSE,
                "e".repeat(64), "Other user", NOW, NOW.plusSeconds(300)));

        List<Confirmation> pendingForA = confirmationRepository
                .findByUserIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
                        USER_A, ConfirmationStatus.PENDING, NOW);
        assertThat(pendingForA).extracting(Confirmation::getId).containsExactly(active.getId());

        assertThatThrownBy(() -> confirmationRepository.saveAndFlush(new Confirmation(
                USER_B, UUID.randomUUID(), ConfirmationOperationType.DELETE_EXPENSE,
                duplicateHash, "Dup", NOW, NOW.plusSeconds(300))))
                .isInstanceOfAny(DataIntegrityViolationException.class, jakarta.persistence.PersistenceException.class);
    }
}
