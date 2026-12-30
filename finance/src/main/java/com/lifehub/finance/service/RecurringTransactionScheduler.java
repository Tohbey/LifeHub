package com.lifehub.finance.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.lifehub.finance.model.entity.RecurringTransaction;
import com.lifehub.finance.model.entity.Transaction;
import com.lifehub.finance.model.event.FinanceEvents;
import com.lifehub.finance.repository.RecurringTransactionRepository;
import com.lifehub.finance.repository.TransactionRepository;
import com.lifehub.starter.events.DomainEventPublisher;
import com.lifehub.starter.id.Ids;
import com.lifehub.starter.membership.WorkspaceTimezones;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Raises the time-based work finance owns (ADR 0008). Records each due occurrence of a recurring transaction as an
 * ordinary transaction (published as transaction.created and checked against its budget), and publishes
 * subscription.renewal.due when a reminder time arrives. Rows are locked with SKIP LOCKED, and each occurrence is
 * recorded at most once (a unique key backs this up), so several finance instances never double-record.
 *
 * <p>Occurrences missed while finance was down are caught up: a bill that fell due still happened. Reminders that
 * were missed are not sent late once their occurrence has been recorded.
 */
@Component
@ConditionalOnProperty(name = "lifehub.finance.scheduler-enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
class RecurringTransactionScheduler {

    /** At most this many occurrences of one rule are caught up per run; the next run carries on. */
    static final int MAX_CATCH_UP = 31;

    private final RecurringTransactionRepository rules;
    private final TransactionRepository transactions;
    private final BudgetMonitor budgetMonitor;
    private final DomainEventPublisher events;
    private final WorkspaceTimezones zones;
    private final Clock clock;

    /** Runs every minute: records due occurrences. */
    @Scheduled(fixedDelayString = "${lifehub.finance.scan-interval-ms:60000}")
    @Transactional
    public void recordDueOccurrences() {
        Instant now = clock.instant();
        for (RecurringTransaction rule : rules.lockDue(now)) {
            ZoneId zone = zones.zoneOf(rule.getWorkspaceId());
            for (int i = 0; i < MAX_CATCH_UP && rule.getNextRunAt() != null && !rule.getNextRunAt().isAfter(now); i++) {
                LocalDate occurrence = rule.getNextRunOn();
                record(rule, occurrence, zone, now);
                RecurringSchedule.scheduleFrom(rule, occurrence.plusDays(1), zone);
            }
        }
    }

    /** Runs every minute: announces subscription renewals whose reminder time has come. */
    @Scheduled(fixedDelayString = "${lifehub.finance.scan-interval-ms:60000}")
    @Transactional
    public void announceRenewals() {
        Instant now = clock.instant();
        List<RecurringTransaction> due = rules.lockDueReminders(now);
        for (RecurringTransaction rule : due) {
            LocalDate occurrence = rule.getNextRunOn();
            if (occurrence != null && rule.getNextRunAt().isAfter(now)) {
                events.publish(FinanceEvents.SUBSCRIPTION_RENEWAL_DUE, rule.getWorkspaceId(), null,
                        new FinanceEvents.SubscriptionRenewalDue(rule.getId(), rule.getDescription(),
                                Money.format(rule.getAmount()), rule.getCurrency(), occurrence, rule.getPayerUserId()));
            }
            rule.reminderSent(occurrence);
        }
    }

    /** Records one occurrence, unless it already was (for example before the rule was paused and resumed). */
    private void record(RecurringTransaction rule, LocalDate occurrence, ZoneId zone, Instant now) {
        if (transactions.existsByRecurringTransactionIdAndRecurringOccurrenceOn(rule.getId(), occurrence)) {
            return;
        }
        Transaction t = transactions.save(Transaction.fromRule(Ids.newId(), rule, occurrence,
                RecurringSchedule.runAt(occurrence, zone), now));
        rule.recorded(t.getId());
        events.publish(FinanceEvents.TRANSACTION_CREATED, t.getWorkspaceId(), null,
                new FinanceEvents.TransactionCreated(t.getId(), t.getType().name(), t.getDescription(),
                        Money.format(t.getAmount()), t.getCurrency(), t.getCategoryId(), t.getPayerUserId(),
                        t.getOccurredAt(), List.of(), rule.getId()));
        budgetMonitor.check(t, null);
        log.debug("Recorded occurrence {} of recurring transaction {}", occurrence, rule.getId());
    }
}
