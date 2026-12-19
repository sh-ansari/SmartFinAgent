package com.smartfinagent.repository;

import com.smartfinagent.entity.BudgetAlertEvent;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BudgetAlertEventRepository extends JpaRepository<BudgetAlertEvent, UUID> {

    Optional<BudgetAlertEvent> findByBudgetIdAndBudgetMonthAndThresholdPercent(
            UUID budgetId,
            LocalDate budgetMonth,
            Integer thresholdPercent
    );

    List<BudgetAlertEvent> findByUserIdAndBudgetMonthOrderByTriggeredAtAscThresholdPercentAsc(
            String userId,
            LocalDate budgetMonth
    );

    List<BudgetAlertEvent> findByBudgetIdAndUserIdOrderByThresholdPercentAsc(UUID budgetId, String userId);

    void deleteByBudgetIdAndUserId(UUID budgetId, String userId);
}
