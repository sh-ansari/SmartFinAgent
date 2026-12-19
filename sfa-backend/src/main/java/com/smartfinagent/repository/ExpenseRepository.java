package com.smartfinagent.repository;

import com.smartfinagent.entity.Expense;
import com.smartfinagent.entity.ExpenseCategory;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpenseRepository extends JpaRepository<Expense, UUID> {

    Optional<Expense> findByIdAndUserId(UUID id, String userId);

    boolean existsByIdAndUserId(UUID id, String userId);

    List<Expense> findByUserIdOrderByExpenseDateDescCreatedAtDesc(String userId);

    List<Expense> findByUserIdAndExpenseDateBetweenOrderByExpenseDateDescCreatedAtDesc(
            String userId,
            LocalDate startDate,
            LocalDate endDate
    );

    List<Expense> findByUserIdAndCategoryOrderByExpenseDateDescCreatedAtDesc(
            String userId,
            ExpenseCategory category
    );

    List<Expense> findByUserIdAndCategoryAndExpenseDateBetweenOrderByExpenseDateDescCreatedAtDesc(
            String userId,
            ExpenseCategory category,
            LocalDate startDate,
            LocalDate endDate
    );

    List<Expense> findByUserIdAndMerchantContainingIgnoreCaseOrderByExpenseDateDescCreatedAtDesc(
            String userId,
            String merchant
    );
}
