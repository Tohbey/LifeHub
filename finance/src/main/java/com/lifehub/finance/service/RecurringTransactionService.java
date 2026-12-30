package com.lifehub.finance.service;

import java.util.UUID;

import org.springframework.data.domain.Pageable;

import com.lifehub.finance.model.dto.CreateRecurringTransactionRequest;
import com.lifehub.finance.model.dto.RecurringTransactionDTO;
import com.lifehub.finance.model.dto.SubscriptionSummaryDTO;
import com.lifehub.finance.model.dto.UpdateRecurringTransactionRequest;
import com.lifehub.starter.web.PageResponse;

/**
 * Recurring income and expenses, subscriptions among them. Every member can see and create them; the creator,
 * the payer or an admin changes them. {@link RecurringTransactionScheduler} records the occurrences.
 */
public interface RecurringTransactionService {

    /** Pages through the rules; {@code subscription} true or false narrows to subscriptions or the others. */
    PageResponse<RecurringTransactionDTO> getRules(UUID workspaceId, Boolean subscription, Pageable pageable);

    /** One rule. */
    RecurringTransactionDTO getRule(UUID workspaceId, UUID ruleId);

    /** Creates a rule; its first occurrence is the first one on or after today. */
    RecurringTransactionDTO createRule(UUID workspaceId, CreateRecurringTransactionRequest request);

    /** Changes a rule for occurrences from now on. */
    RecurringTransactionDTO updateRule(UUID workspaceId, UUID ruleId, UpdateRecurringTransactionRequest request);

    /** Deletes a rule. Transactions it already recorded stay. */
    void deleteRule(UUID workspaceId, UUID ruleId);

    /** What active subscriptions cost, and which renew within {@code days} days. */
    SubscriptionSummaryDTO getSubscriptionSummary(UUID workspaceId, int days);
}
