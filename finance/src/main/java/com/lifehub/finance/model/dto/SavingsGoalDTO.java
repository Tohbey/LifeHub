package com.lifehub.finance.model.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * @param percent       saved as a whole percentage of the target, capped at 100
 * @param remaining     what is still to save, never negative
 * @param monthlyNeeded what to save each month to reach the target by its date, or null without a date or once
 *                      reached
 * @param reachedAt     when the target was first reached, or null
 */
public record SavingsGoalDTO(UUID id, String name, BigDecimal targetAmount, BigDecimal savedAmount,
        BigDecimal remaining, String currency, LocalDate targetDate, int percent, BigDecimal monthlyNeeded,
        Instant reachedAt, UUID createdByUserId, Instant createdAt) {
}
