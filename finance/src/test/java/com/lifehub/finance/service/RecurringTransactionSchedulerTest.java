package com.lifehub.finance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.lifehub.finance.model.entity.RecurringTransaction;
import com.lifehub.finance.model.entity.Transaction;
import com.lifehub.finance.model.event.FinanceEvents;
import com.lifehub.finance.repository.RecurringTransactionRepository;
import com.lifehub.finance.repository.TransactionRepository;
import com.lifehub.starter.events.DomainEventPublisher;
import com.lifehub.starter.membership.WorkspaceTimezones;
import com.lifehub.starter.recurrence.Frequency;

class RecurringTransactionSchedulerTest {

    private static final ZoneId LONDON = ZoneId.of("Europe/London");
    private static final Instant NOW = Instant.parse("2026-11-22T10:00:00Z");

    private final RecurringTransactionRepository rules = mock(RecurringTransactionRepository.class);
    private final TransactionRepository transactions = mock(TransactionRepository.class);
    private final BudgetMonitor budgetMonitor = mock(BudgetMonitor.class);
    private final DomainEventPublisher events = mock(DomainEventPublisher.class);
    private final WorkspaceTimezones zones = mock(WorkspaceTimezones.class);
    private final RecurringTransactionScheduler scheduler = new RecurringTransactionScheduler(rules, transactions,
            budgetMonitor, events, zones, Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void setUp() {
        when(zones.zoneOf(any())).thenReturn(LONDON);
        when(transactions.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void missedOccurrencesAreCaughtUpAndTheRuleMovesOn() {
        // Weekly from Sunday 1 November; finance was down, so the 1st, 8th, 15th and 22nd are all due.
        RecurringTransaction rule = RecurringScheduleTest.rule(false, Frequency.WEEKLY, 1, LocalDate.of(2026, 11, 1), null);
        RecurringSchedule.scheduleFrom(rule, LocalDate.of(2026, 11, 1), LONDON);
        when(rules.lockDue(NOW)).thenReturn(List.of(rule));

        scheduler.recordDueOccurrences();

        ArgumentCaptor<Transaction> saved = ArgumentCaptor.forClass(Transaction.class);
        verify(transactions, times(4)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(Transaction::getRecurringOccurrenceOn).containsExactly(
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 8), LocalDate.of(2026, 11, 15), LocalDate.of(2026, 11, 22));
        assertThat(saved.getAllValues().get(3).getOccurredAt()).isEqualTo(Instant.parse("2026-11-22T00:00:00Z"));
        assertThat(rule.getNextRunOn()).isEqualTo(LocalDate.of(2026, 11, 29));
        assertThat(rule.getLastTransactionId()).isEqualTo(saved.getAllValues().get(3).getId());
        verify(events, times(4)).publish(eq(FinanceEvents.TRANSACTION_CREATED), eq(rule.getWorkspaceId()), isNull(), any());
        verify(budgetMonitor, times(4)).check(any(), isNull());
    }

    @Test
    void anOccurrenceAlreadyRecordedIsNotRecordedAgain() {
        RecurringTransaction rule = RecurringScheduleTest.rule(false, Frequency.MONTHLY, 1, LocalDate.of(2026, 11, 22), null);
        RecurringSchedule.scheduleFrom(rule, LocalDate.of(2026, 11, 22), LONDON);
        when(rules.lockDue(NOW)).thenReturn(List.of(rule));
        when(transactions.existsByRecurringTransactionIdAndRecurringOccurrenceOn(rule.getId(), LocalDate.of(2026, 11, 22)))
                .thenReturn(true);

        scheduler.recordDueOccurrences();

        verify(transactions, never()).save(any());
        assertThat(rule.getNextRunOn()).isEqualTo(LocalDate.of(2026, 12, 22));
    }

    @Test
    void aDueReminderIsAnnouncedOnceForTheComingRenewal() {
        RecurringTransaction rule = RecurringScheduleTest.rule(true, Frequency.MONTHLY, 1, LocalDate.of(2026, 11, 24), 3);
        RecurringSchedule.scheduleFrom(rule, LocalDate.of(2026, 11, 22), LONDON);
        assertThat(rule.getRemindAt()).isEqualTo(Instant.parse("2026-11-21T09:00:00Z"));
        when(rules.lockDueReminders(NOW)).thenReturn(List.of(rule));

        scheduler.announceRenewals();

        verify(events).publish(eq(FinanceEvents.SUBSCRIPTION_RENEWAL_DUE), eq(rule.getWorkspaceId()), isNull(),
                eq(new FinanceEvents.SubscriptionRenewalDue(rule.getId(), "Netflix", "10.00", "GBP",
                        LocalDate.of(2026, 11, 24), rule.getPayerUserId())));
        assertThat(rule.getRemindAt()).isNull();
        assertThat(rule.getReminderSentFor()).isEqualTo(LocalDate.of(2026, 11, 24));
    }
}
