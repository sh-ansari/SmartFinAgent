package com.smartfinagent.dto;

import java.util.List;

public record BudgetAlertsCheckResponse(
        int year,
        int month,
        List<BudgetAlertResponse> newlyTriggeredAlerts,
        List<BudgetAlertResponse> activeAlerts
) {
}
