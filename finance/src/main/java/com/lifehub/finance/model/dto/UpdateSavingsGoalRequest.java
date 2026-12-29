package com.lifehub.finance.model.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Fields left out are unchanged. {@code clearTargetDate} removes the target date. The currency cannot change. */
public record UpdateSavingsGoalRequest(
        @Size(min = 1, max = 100) String name,
        @Positive @Digits(integer = 15, fraction = 2) BigDecimal targetAmount,
        LocalDate targetDate,
        Boolean clearTargetDate) {
}
