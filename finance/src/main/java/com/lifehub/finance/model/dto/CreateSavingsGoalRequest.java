package com.lifehub.finance.model.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** A new savings goal. {@code targetDate} (a local day) is optional; with one, the goal shows what to save a month. */
public record CreateSavingsGoalRequest(
        @NotBlank @Size(max = 100) String name,
        @NotNull @Positive @Digits(integer = 15, fraction = 2) BigDecimal targetAmount,
        @NotNull @Pattern(regexp = "[A-Z]{3}", message = "must be an ISO 4217 code such as GBP") String currency,
        LocalDate targetDate) {
}
