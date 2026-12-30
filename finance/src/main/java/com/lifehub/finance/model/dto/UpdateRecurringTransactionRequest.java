package com.lifehub.finance.model.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Fields left out are unchanged. The type, currency and schedule cannot change: delete the rule and create a new one.
 * Changes apply to occurrences from now on; transactions already recorded are not touched. {@code paused} stops
 * recording (and reminders) until set back to false; occurrences while paused are skipped, not caught up.
 */
public record UpdateRecurringTransactionRequest(
        @Size(min = 1, max = 200) String description,
        @Positive @Digits(integer = 15, fraction = 2) BigDecimal amount,
        UUID categoryId,
        Boolean clearCategory,
        UUID payerUserId,
        Boolean subscription,
        LocalDate until,
        Boolean clearUntil,
        @Min(1) @Max(30) Integer reminderDaysBefore,
        Boolean clearReminder,
        Boolean paused) {
}
