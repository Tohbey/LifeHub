package com.lifehub.finance.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class SavingsMathTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 22);

    @Test
    void percentRoundsDownAndStopsAtAHundred() {
        assertThat(SavingsMath.percent(new BigDecimal("300.00"), new BigDecimal("199.99"))).isEqualTo(66);
        assertThat(SavingsMath.percent(new BigDecimal("300.00"), new BigDecimal("450.00"))).isEqualTo(100);
        assertThat(SavingsMath.percent(new BigDecimal("300.00"), BigDecimal.ZERO)).isZero();
    }

    @Test
    void remainingIsNeverNegative() {
        assertThat(SavingsMath.remaining(new BigDecimal("100.00"), new BigDecimal("120.00"))).isEqualByComparingTo("0");
        assertThat(SavingsMath.remaining(new BigDecimal("100.00"), new BigDecimal("40.50"))).isEqualByComparingTo("59.50");
    }

    @Test
    void aPartMonthCountsAndTheAmountRoundsUpToThePenny() {
        // 22 Nov to 1 Mar: three months and a bit, so four instalments.
        assertThat(SavingsMath.monthlyNeeded(new BigDecimal("1000.00"), LocalDate.of(2027, 3, 1), TODAY))
                .isEqualByComparingTo("250.00");
        // Exactly three months.
        assertThat(SavingsMath.monthlyNeeded(new BigDecimal("100.00"), LocalDate.of(2027, 2, 22), TODAY))
                .isEqualByComparingTo("33.34");
    }

    @Test
    void aPassedDateNeedsEverythingNowAndNoDateNeedsNothing() {
        assertThat(SavingsMath.monthlyNeeded(new BigDecimal("80.00"), LocalDate.of(2026, 1, 1), TODAY))
                .isEqualByComparingTo("80.00");
        assertThat(SavingsMath.monthlyNeeded(new BigDecimal("80.00"), null, TODAY)).isNull();
        assertThat(SavingsMath.monthlyNeeded(new BigDecimal("0.00"), LocalDate.of(2027, 1, 1), TODAY)).isNull();
    }
}
