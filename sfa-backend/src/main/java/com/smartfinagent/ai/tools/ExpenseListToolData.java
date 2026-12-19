package com.smartfinagent.ai.tools;

import com.smartfinagent.dto.ExpenseResponse;
import java.util.List;

public record ExpenseListToolData(
        int totalMatched,
        int returnedCount,
        boolean truncated,
        List<ExpenseResponse> expenses
) {
}
