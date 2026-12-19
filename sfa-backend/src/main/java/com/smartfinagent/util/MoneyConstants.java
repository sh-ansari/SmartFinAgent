package com.smartfinagent.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneId;
import java.util.Locale;

public final class MoneyConstants {

    public static final String DEFAULT_CURRENCY = "INR";
    public static final int MONEY_SCALE = 2;
    public static final RoundingMode DEFAULT_ROUNDING_MODE = RoundingMode.HALF_UP;
    public static final String MIN_AMOUNT_STR = "0.01";
    public static final String MAX_AMOUNT_STR = "999999999999.99";
    public static final BigDecimal MIN_AMOUNT = new BigDecimal(MIN_AMOUNT_STR);
    public static final BigDecimal MAX_AMOUNT = new BigDecimal(MAX_AMOUNT_STR);
    public static final ZoneId DEFAULT_ZONE_ID = ZoneId.of("Asia/Kolkata");

    private MoneyConstants() {
    }

    public static BigDecimal normalizeAmount(BigDecimal amount) {
        if (amount == null) {
            return null;
        }
        return amount.setScale(MONEY_SCALE, DEFAULT_ROUNDING_MODE);
    }

    public static String normalizeCurrency(String currency) {
        if (currency == null || currency.isBlank()) {
            return DEFAULT_CURRENCY;
        }
        return currency.trim().toUpperCase(Locale.ROOT);
    }

    public static String normalizeOptionalText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
