package com.lifehub.finance.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Optional;

import com.lifehub.finance.model.entity.RecurringTransaction;
import com.lifehub.starter.recurrence.RecurrenceCalculator;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * When a recurring transaction's occurrences fall and what it costs. An occurrence is recorded at the start of its
 * local day. A subscription's reminder is due at 09:00 local time {@code reminderDaysBefore} days earlier.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RecurringSchedule {

    /** Local time reminders are sent at. */
    static final LocalTime REMINDER_TIME = LocalTime.of(9, 0);

    /** The rule's first occurrence on or after {@code on}, if the series has one. */
    public static Optional<LocalDate> nextOnOrAfter(RecurringTransaction rule, LocalDate on) {
        return RecurrenceCalculator.nextDateOnOrAfter(rule.getStartsOn(),
                new RecurrenceCalculator.Rule(rule.getFrequency(), rule.getInterval(), rule.getUntil()), on);
    }

    /**
     * Points the rule at its first occurrence on or after {@code on}, or ends it. A reminder already sent for that
     * occurrence is not sent again.
     */
    public static void scheduleFrom(RecurringTransaction rule, LocalDate on, ZoneId zone) {
        LocalDate next = nextOnOrAfter(rule, on).orElse(null);
        if (next == null) {
            rule.scheduleNext(null, null, null);
            return;
        }
        Instant remindAt = !rule.isSubscription() || rule.getReminderDaysBefore() == null
                || next.equals(rule.getReminderSentFor()) ? null
                : next.minusDays(rule.getReminderDaysBefore()).atTime(REMINDER_TIME).atZone(zone).toInstant();
        rule.scheduleNext(next, runAt(next, zone), remindAt);
    }

    /** When an occurrence on this local day is recorded: the start of the day. */
    public static Instant runAt(LocalDate day, ZoneId zone) {
        return day.atStartOfDay(zone).toInstant();
    }

    /** The average cost per month: the yearly cost over twelve, rounded to the penny. */
    public static BigDecimal monthlyCost(RecurringTransaction rule) {
        return perYear(rule).divide(BigDecimal.valueOf(12), MathContext.DECIMAL64).setScale(2, RoundingMode.HALF_UP);
    }

    /** The cost per year, unrounded: the amount times the occurrences in a year. */
    public static BigDecimal perYear(RecurringTransaction rule) {
        BigDecimal perYear = switch (rule.getFrequency()) {
            case DAILY -> BigDecimal.valueOf(365);
            case WEEKLY -> BigDecimal.valueOf(52);
            case MONTHLY -> BigDecimal.valueOf(12);
            case YEARLY -> BigDecimal.ONE;
        };
        return rule.getAmount().multiply(perYear).divide(BigDecimal.valueOf(rule.getInterval()), MathContext.DECIMAL64);
    }
}
