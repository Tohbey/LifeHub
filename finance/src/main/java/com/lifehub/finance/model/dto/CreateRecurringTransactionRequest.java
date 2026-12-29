package com.lifehub.finance.model.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import com.lifehub.finance.model.entity.EntryType;
import com.lifehub.starter.recurrence.Frequency;

/**
 * Records {@code amount} every {@code interval} days, weeks, months or years, counted from {@code startsOn} (a local
 * day). Occurrences before today are not recorded: a start date in the past only sets the day the series falls on.
 * {@code subscription} marks an expense as a subscription; {@code reminderDaysBefore} reminds members ahead of each
 * occurrence. {@code payerUserId} defaults to the caller.
 */
public record CreateRecurringTransactionRequest(
        @NotNull EntryType type,
        @NotBlank @Size(max = 200) String description,
        @NotNull @Positive @Digits(integer = 15, fraction = 2) BigDecimal amount,
        @NotNull @Pattern(regexp = "[A-Z]{3}", message = "must be an ISO 4217 code such as GBP") String currency,
        UUID categoryId,
        UUID payerUserId,
        Boolean subscription,
        @NotNull Frequency frequency,
        @NotNull @Min(1) @Max(99) Integer interval,
        @NotNull LocalDate startsOn,
        LocalDate until,
        @Min(1) @Max(30) Integer reminderDaysBefore) {
}
