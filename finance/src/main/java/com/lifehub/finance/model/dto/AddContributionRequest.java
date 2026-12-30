package com.lifehub.finance.model.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Money put into a goal, in the goal's currency. A negative amount withdraws, down to nothing saved. */
public record AddContributionRequest(
        @NotNull @Digits(integer = 15, fraction = 2) BigDecimal amount,
        @Size(max = 200) String note) {
}
