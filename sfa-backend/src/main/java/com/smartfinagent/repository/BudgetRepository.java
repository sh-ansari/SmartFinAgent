package com.smartfinagent.repository;

import com.smartfinagent.entity.Budget;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BudgetRepository extends JpaRepository<Budget, UUID> {

    Optional<Budget> findByIdAndUserId(UUID id, String userId);

    Optional<Budget> findByUserIdAndScopeKeyAndBudgetMonth(String userId, String scopeKey, LocalDate budgetMonth);

    boolean existsByUserIdAndScopeKeyAndBudgetMonth(String userId, String scopeKey, LocalDate budgetMonth);

    List<Budget> findByUserIdAndBudgetMonthOrderByScopeKeyAsc(String userId, LocalDate budgetMonth);

    List<Budget> findByUserIdOrderByBudgetMonthDescScopeKeyAsc(String userId);
}
