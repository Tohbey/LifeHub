package com.lifehub.finance.model.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * What a workspace's active subscriptions cost, per currency, and which renew soon.
 *
 * @param upcoming active subscriptions renewing within the next {@code days} days, soonest first
 */
public record SubscriptionSummaryDTO(List<CurrencyTotal> totals, int days, List<Renewal> upcoming) {

    /** Active subscriptions in one currency; paused ones are left out. */
    public record CurrencyTotal(String currency, int count, BigDecimal monthlyCost, BigDecimal yearlyCost) {
    }

    /** One upcoming renewal. */
    public record Renewal(UUID recurringTransactionId, String description, BigDecimal amount, String currency,
            LocalDate renewsOn) {
    }
}
