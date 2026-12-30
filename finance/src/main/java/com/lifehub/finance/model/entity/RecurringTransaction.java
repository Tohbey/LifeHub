package com.lifehub.finance.model.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.lifehub.starter.persistence.AssignedIdEntity;
import com.lifehub.starter.recurrence.Frequency;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * A rule that records the same income or expense on a schedule, for example rent on the 1st of each month. A
 * subscription is a recurring expense with {@code subscription} set: it is tracked on its own page and can remind
 * members before it renews. Occurrences are local days in the workspace's timezone, counted from
 * {@code startsOn} so a monthly rule on the 31st falls on the last day of shorter months without drifting.
 */
@Entity
@Table(name = "recurring_transactions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecurringTransaction extends AssignedIdEntity {

    /** The workspace it belongs to. */
    @Column(name = "workspace_id", nullable = false, updatable = false)
    private UUID workspaceId;

    /** Income or expense. */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "type", nullable = false, updatable = false)
    private EntryType type;

    /** What it is, for example "Rent" or "Netflix". */
    @Column(name = "description", nullable = false)
    private String description;

    /** The amount of each occurrence. */
    @Column(name = "amount", nullable = false)
    private BigDecimal amount;

    /** ISO 4217 currency code. */
    @Column(name = "currency", nullable = false, updatable = false)
    private String currency;

    /** The category each transaction gets, or null. */
    @Column(name = "category_id")
    private UUID categoryId;

    /** The member who pays or receives it. */
    @Column(name = "payer_user_id", nullable = false)
    private UUID payerUserId;

    /** True for a subscription. */
    @Column(name = "subscription", nullable = false)
    private boolean subscription;

    /** How often it repeats. */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "frequency", nullable = false, updatable = false)
    private Frequency frequency;

    /** Every N days, weeks, months or years. */
    @Column(name = "repeat_interval", nullable = false, updatable = false)
    private int interval;

    /** Local day of the first occurrence. */
    @Column(name = "starts_on", nullable = false, updatable = false)
    private LocalDate startsOn;

    /** Last local day an occurrence may fall on, or null for no end. */
    @Column(name = "ends_on")
    private LocalDate until;

    /** Local day of the next occurrence, or null once the series has ended. */
    @Column(name = "next_run_on")
    private LocalDate nextRunOn;

    /** When the next occurrence is recorded, or null once the series has ended. */
    @Column(name = "next_run_at")
    private Instant nextRunAt;

    /** Days before an occurrence to remind members, or null for no reminder. */
    @Column(name = "reminder_days_before")
    private Integer reminderDaysBefore;

    /** When the next reminder is due, or null. */
    @Column(name = "remind_at")
    private Instant remindAt;

    /** The occurrence the last reminder was sent for, or null. */
    @Column(name = "reminder_sent_for")
    private LocalDate reminderSentFor;

    /** A paused rule records nothing and sends no reminders until resumed. */
    @Column(name = "paused", nullable = false)
    private boolean paused;

    /** The transaction the last occurrence recorded, or null. */
    @Column(name = "last_transaction_id")
    private UUID lastTransactionId;

    /** The member who created it. */
    @Column(name = "created_by_user_id", nullable = false, updatable = false)
    private UUID createdByUserId;

    /** When it was created. */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** When it last changed. */
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Creates a rule. Call {@link #scheduleNext} afterwards with its first occurrence. */
    public RecurringTransaction(UUID id, UUID workspaceId, EntryType type, String description, BigDecimal amount,
            String currency, UUID categoryId, UUID payerUserId, boolean subscription, Frequency frequency, int interval,
            LocalDate startsOn, LocalDate until, Integer reminderDaysBefore, UUID createdByUserId, Instant now) {
        super(id);
        this.workspaceId = workspaceId;
        this.type = type;
        this.description = description;
        this.amount = amount;
        this.currency = currency;
        this.categoryId = categoryId;
        this.payerUserId = payerUserId;
        this.subscription = subscription;
        this.frequency = frequency;
        this.interval = interval;
        this.startsOn = startsOn;
        this.until = until;
        this.reminderDaysBefore = reminderDaysBefore;
        this.createdByUserId = createdByUserId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Replaces the editable fields. Call {@link #scheduleNext} afterwards, since the end or reminder may change. */
    public void update(String description, BigDecimal amount, UUID categoryId, UUID payerUserId, boolean subscription,
            LocalDate until, Integer reminderDaysBefore, boolean paused, Instant now) {
        this.description = description;
        this.amount = amount;
        this.categoryId = categoryId;
        this.payerUserId = payerUserId;
        this.subscription = subscription;
        this.until = until;
        this.reminderDaysBefore = reminderDaysBefore;
        this.paused = paused;
        this.updatedAt = now;
    }

    /**
     * Points the rule at its next occurrence (null when the series has ended), with the instant it is recorded
     * and the instant its reminder is due.
     */
    public void scheduleNext(LocalDate on, Instant runAt, Instant remindAt) {
        this.nextRunOn = on;
        this.nextRunAt = on == null ? null : runAt;
        this.remindAt = on == null || reminderDaysBefore == null ? null : remindAt;
    }

    /** Records the transaction an occurrence produced. */
    public void recorded(UUID transactionId) {
        this.lastTransactionId = transactionId;
    }

    /** Records that the reminder for this occurrence was sent. */
    public void reminderSent(LocalDate occurrence) {
        this.reminderSentFor = occurrence;
        this.remindAt = null;
    }
}
