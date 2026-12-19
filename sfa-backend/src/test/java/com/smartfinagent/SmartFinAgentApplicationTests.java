package com.smartfinagent;

import static org.assertj.core.api.Assertions.assertThat;

import com.smartfinagent.ai.FinanceAssistant;
import com.smartfinagent.dto.CreateExpenseRequest;
import com.smartfinagent.dto.ExpenseResponse;
import com.smartfinagent.entity.ExpenseCategory;
import com.smartfinagent.service.ExpenseService;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class SmartFinAgentApplicationTests {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private Clock applicationClock;

    @Autowired
    private ExpenseService expenseService;

    @Test
    void contextLoadsWithH2AndAsiaKolkataClock() throws SQLException {
        assertThat(applicationClock.getZone()).isEqualTo(ZoneId.of("Asia/Kolkata"));
        assertThat(applicationContext.getBeansOfType(FinanceAssistant.class)).isEmpty();

        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            assertThat(connection.isValid(2)).isTrue();
            assertThat(metaData.getDatabaseProductName()).containsIgnoringCase("H2");
        }
    }

    @Test
    void expenseServicePersistsAndRetrievesExpenseThroughH2() {
        String userId = "smoke-test-user";
        ExpenseResponse created = expenseService.createExpense(userId, new CreateExpenseRequest(
                new BigDecimal("500.00"),
                "INR",
                "Swiggy",
                "Integration smoke test",
                ExpenseCategory.FOOD,
                LocalDate.of(2026, 12, 19)
        ));

        assertThat(created.id()).isNotNull();
        assertThat(created.createdAt()).isNotNull();
        assertThat(created.updatedAt()).isNotNull();

        ExpenseResponse retrieved = expenseService.getExpenseById(userId, created.id());
        assertThat(retrieved.id()).isEqualTo(created.id());
        assertThat(retrieved.amount()).isEqualByComparingTo("500.00");
        assertThat(retrieved.currency()).isEqualTo("INR");
        assertThat(retrieved.merchant()).isEqualTo("Swiggy");
        assertThat(retrieved.category()).isEqualTo(ExpenseCategory.FOOD);

        expenseService.deleteExpense(userId, created.id());
    }
}
