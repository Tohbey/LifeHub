package com.lifehub.finance.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** Progress figures for a savings goal. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SavingsMath {

    /** What is still to save, never negative. */
    public static BigDecimal remaining(BigDecimal target, BigDecimal saved) {
        return target.subtract(saved).max(BigDecimal.ZERO).setScale(2, RoundingMode.UNNECESSARY);
    }

    /** Saved as a whole percentage of the target, rounded down and capped at 100. */
    public static int percent(BigDecimal target, BigDecimal saved) {
        if (saved.signum() <= 0) {
            return 0;
        }
        return Math.min(100, saved.multiply(BigDecimal.valueOf(100)).divide(target, 0, RoundingMode.DOWN).intValue());
    }

    /**
     * What to save each month, rounded up to the penny, to reach the target by {@code targetDate}. A part month
     * counts as a month; a date that has passed means everything is needed now. Null without a date or when
     * nothing remains.
     */
    public static BigDecimal monthlyNeeded(BigDecimal remaining, LocalDate targetDate, LocalDate today) {
        if (targetDate == null || remaining.signum() == 0) {
            return null;
        }
        long months = ChronoUnit.MONTHS.between(today, targetDate);
        if (today.plusMonths(months).isBefore(targetDate)) {
            months++;
        }
        return remaining.divide(BigDecimal.valueOf(Math.max(1, months)), 2, RoundingMode.UP);
    }
}
