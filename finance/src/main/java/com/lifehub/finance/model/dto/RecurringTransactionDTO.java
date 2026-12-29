package com.lifehub.finance.model.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.lifehub.finance.model.entity.EntryType;
import com.lifehub.starter.recurrence.Frequency;

/**
 * @param nextRunOn         the local day of the next occurrence, or null once the series has ended
 * @param monthlyCost       what the rule averages per month, rounded to the penny
 * @param lastTransactionId the transaction the last occurrence recorded, or null
 */
public record RecurringTransactionDTO(UUID id, EntryType type, String description, BigDecimal amount, String currency,
        UUID categoryId, UUID payerUserId, boolean subscription, Frequency frequency, int interval, LocalDate startsOn,
        LocalDate until, LocalDate nextRunOn, Integer reminderDaysBefore, boolean paused, BigDecimal monthlyCost,
        UUID lastTransactionId, UUID createdByUserId, Instant createdAt) {
}
