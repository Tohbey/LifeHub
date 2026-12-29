package com.lifehub.finance.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.lifehub.finance.model.entity.EntryType;
import com.lifehub.finance.model.entity.RecurringTransaction;
import com.lifehub.starter.recurrence.Frequency;

class RecurringScheduleTest {

    private static final ZoneId LONDON = ZoneId.of("Europe/London");

    @Test
    void schedulesTheFirstOccurrenceOnOrAfterTheDayAndItsReminderAtNineLocal() {
        RecurringTransaction netflix = rule(true, Frequency.MONTHLY, 1, LocalDate.of(2025, 3, 15), 3);

        RecurringSchedule.scheduleFrom(netflix, LocalDate.of(2026, 11, 22), LONDON);

        assertThat(netflix.getNextRunOn()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(netflix.getNextRunAt()).isEqualTo(Instant.parse("2026-12-15T00:00:00Z"));
        assertThat(netflix.getRemindAt()).isEqualTo(Instant.parse("2026-12-12T09:00:00Z"));
    }

    @Test
    void aReminderAlreadySentForThatOccurrenceIsNotScheduledAgain() {
        RecurringTransaction netflix = rule(true, Frequency.MONTHLY, 1, LocalDate.of(2026, 11, 25), 3);
        netflix.reminderSent(LocalDate.of(2026, 11, 25));

        RecurringSchedule.scheduleFrom(netflix, LocalDate.of(2026, 11, 22), LONDON);

        assertThat(netflix.getNextRunOn()).isEqualTo(LocalDate.of(2026, 11, 25));
        assertThat(netflix.getRemindAt()).isNull();
    }

    @Test
    void onlySubscriptionsGetReminders() {
        RecurringTransaction rent = rule(false, Frequency.MONTHLY, 1, LocalDate.of(2026, 12, 1), 3);
        RecurringSchedule.scheduleFrom(rent, LocalDate.of(2026, 11, 22), LONDON);
        assertThat(rent.getRemindAt()).isNull();
    }

    @Test
    void monthlyCostAveragesTheYear() {
        assertThat(RecurringSchedule.monthlyCost(rule(true, Frequency.WEEKLY, 1, LocalDate.of(2026, 1, 1), null)))
                .isEqualByComparingTo("43.33"); // 10 x 52 / 12
        assertThat(RecurringSchedule.monthlyCost(rule(true, Frequency.YEARLY, 1, LocalDate.of(2026, 1, 1), null)))
                .isEqualByComparingTo("0.83");
        assertThat(RecurringSchedule.monthlyCost(rule(true, Frequency.MONTHLY, 3, LocalDate.of(2026, 1, 1), null)))
                .isEqualByComparingTo("3.33");
    }

    static RecurringTransaction rule(boolean subscription, Frequency frequency, int interval, LocalDate startsOn,
            Integer reminderDaysBefore) {
        return new RecurringTransaction(UUID.randomUUID(), UUID.randomUUID(), EntryType.EXPENSE, "Netflix",
                new BigDecimal("10.00"), "GBP", null, UUID.randomUUID(), subscription, frequency, interval, startsOn,
                null, reminderDaysBefore, UUID.randomUUID(), Instant.parse("2026-01-01T00:00:00Z"));
    }
}
