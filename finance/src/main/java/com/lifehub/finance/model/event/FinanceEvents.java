package com.lifehub.finance.model.event;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.lifehub.starter.events.EventType;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** Events this service publishes. Must match deploy/docs/events.md (finance.events). Money is a string decimal. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class FinanceEvents {

    public static final String TOPIC = "finance.events";

    public static final EventType TRANSACTION_CREATED = new EventType(TOPIC, "transaction.created", 1);
    public static final EventType TRANSACTION_UPDATED = new EventType(TOPIC, "transaction.updated", 1);
    public static final EventType TRANSACTION_DELETED = new EventType(TOPIC, "transaction.deleted", 1);
    public static final EventType BUDGET_THRESHOLD_EXCEEDED = new EventType(TOPIC, "budget.threshold.exceeded", 1);
    public static final EventType SAVINGS_GOAL_CREATED = new EventType(TOPIC, "savings.goal.created", 1);
    public static final EventType SAVINGS_GOAL_DELETED = new EventType(TOPIC, "savings.goal.deleted", 1);
    public static final EventType SAVINGS_CONTRIBUTION_ADDED = new EventType(TOPIC, "savings.contribution.added", 1);
    public static final EventType SAVINGS_GOAL_REACHED = new EventType(TOPIC, "savings.goal.reached", 1);
    public static final EventType RECURRING_TRANSACTION_CREATED =
            new EventType(TOPIC, "recurring.transaction.created", 1);
    public static final EventType RECURRING_TRANSACTION_UPDATED =
            new EventType(TOPIC, "recurring.transaction.updated", 1);
    public static final EventType RECURRING_TRANSACTION_DELETED =
            new EventType(TOPIC, "recurring.transaction.deleted", 1);
    public static final EventType SUBSCRIPTION_RENEWAL_DUE = new EventType(TOPIC, "subscription.renewal.due", 1);

    public record Split(UUID userId, String amount) {
    }

    /** {@code recurringTransactionId} is the rule that recorded it, or null for one entered by hand. */
    public record TransactionCreated(UUID transactionId, String type, String description, String amount,
            String currency, UUID categoryId, UUID payerUserId, Instant occurredAt, List<Split> splits,
            UUID recurringTransactionId) {
    }

    public record TransactionUpdated(UUID transactionId, List<String> changedFields, String amount, String currency,
            List<Split> splits) {
    }

    public record TransactionDeleted(UUID transactionId) {
    }

    public record BudgetThresholdExceeded(UUID budgetId, UUID categoryId, LocalDate periodStart, LocalDate periodEnd,
            String limit, String spent, String currency, int thresholdPercent) {
    }

    public record SavingsGoalCreated(UUID savingsGoalId, String name, String targetAmount, String currency,
            LocalDate targetDate) {
    }

    public record SavingsGoalDeleted(UUID savingsGoalId, String name) {
    }

    /** {@code amount} is negative for a withdrawal. */
    public record SavingsContributionAdded(UUID savingsGoalId, String name, UUID contributionId, String amount,
            String savedAmount, String targetAmount, String currency) {
    }

    public record SavingsGoalReached(UUID savingsGoalId, String name, String savedAmount, String targetAmount,
            String currency) {
    }

    public record Recurrence(String frequency, int interval, LocalDate startsOn, LocalDate until) {
    }

    public record RecurringTransactionCreated(UUID recurringTransactionId, String type, String description,
            String amount, String currency, UUID categoryId, UUID payerUserId, boolean subscription,
            Recurrence recurrence, LocalDate nextRunOn) {
    }

    public record RecurringTransactionUpdated(UUID recurringTransactionId, String description, List<String> changedFields,
            boolean paused, LocalDate nextRunOn) {
    }

    public record RecurringTransactionDeleted(UUID recurringTransactionId, String description) {
    }

    public record SubscriptionRenewalDue(UUID recurringTransactionId, String description, String amount,
            String currency, LocalDate renewsOn, UUID payerUserId) {
    }
}
