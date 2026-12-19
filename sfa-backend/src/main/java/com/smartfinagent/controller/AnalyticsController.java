package com.smartfinagent.controller;

import com.smartfinagent.dto.MonthlySummaryResponse;
import com.smartfinagent.dto.TopCategoriesResponse;
import com.smartfinagent.exception.InvalidExpenseException;
import com.smartfinagent.security.CurrentUserProvider;
import com.smartfinagent.service.AnalyticsService;
import java.time.YearMonth;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {

    private final AnalyticsService analyticsService;
    private final CurrentUserProvider currentUserProvider;

    public AnalyticsController(AnalyticsService analyticsService, CurrentUserProvider currentUserProvider) {
        this.analyticsService = analyticsService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping("/monthly")
    public ResponseEntity<MonthlySummaryResponse> getMonthlySummary(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) String currency
    ) {
        String userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.ok(analyticsService.getMonthlySummary(userId, toYearMonth(year, month), currency));
    }

    @GetMapping("/categories")
    public ResponseEntity<TopCategoriesResponse> getTopCategories(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) String currency,
            @RequestParam(required = false) Integer limit
    ) {
        String userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.ok(analyticsService.getTopCategories(userId, toYearMonth(year, month), currency, limit));
    }

    static YearMonth toYearMonth(Integer year, Integer month) {
        if (year == null && month == null) {
            return null;
        }
        if (year == null || month == null) {
            throw new InvalidExpenseException("Both year and month must be provided together");
        }
        if (year < 2000 || year > 2100) {
            throw new InvalidExpenseException("year must be between 2000 and 2100");
        }
        if (month < 1 || month > 12) {
            throw new InvalidExpenseException("month must be between 1 and 12");
        }
        return YearMonth.of(year, month);
    }
}
