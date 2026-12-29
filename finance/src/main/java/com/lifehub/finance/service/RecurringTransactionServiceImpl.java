package com.lifehub.finance.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.lifehub.finance.model.dto.CreateRecurringTransactionRequest;
import com.lifehub.finance.model.dto.RecurringTransactionDTO;
import com.lifehub.finance.model.dto.SubscriptionSummaryDTO;
import com.lifehub.finance.model.dto.UpdateRecurringTransactionRequest;
import com.lifehub.finance.model.entity.Category;
import com.lifehub.finance.model.entity.EntryType;
import com.lifehub.finance.model.entity.RecurringTransaction;
import com.lifehub.finance.model.event.FinanceEvents;
import com.lifehub.finance.repository.CategoryRepository;
import com.lifehub.finance.repository.RecurringTransactionRepository;
import com.lifehub.starter.events.DomainEventPublisher;
import com.lifehub.starter.id.Ids;
import com.lifehub.starter.membership.Membership;
import com.lifehub.starter.membership.WorkspaceAccess;
import com.lifehub.starter.membership.WorkspaceRole;
import com.lifehub.starter.membership.WorkspaceTimezones;
import com.lifehub.starter.web.ApiException;
import com.lifehub.starter.web.PageResponse;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
class RecurringTransactionServiceImpl implements RecurringTransactionService {

    private final WorkspaceAccess access;
    private final RecurringTransactionRepository rules;
    private final CategoryRepository categories;
    private final DomainEventPublisher events;
    private final WorkspaceTimezones zones;
    private final Clock clock;

    /** Checks membership, then reads one page. */
    @Override
    @Transactional(readOnly = true)
    public PageResponse<RecurringTransactionDTO> getRules(UUID workspaceId, Boolean subscription, Pageable pageable) {
        access.require(workspaceId);
        return PageResponse.of(rules.search(workspaceId, subscription, pageable), RecurringTransactionServiceImpl::toDto);
    }

    /** Checks membership, then loads the rule from this workspace only. */
    @Override
    @Transactional(readOnly = true)
    public RecurringTransactionDTO getRule(UUID workspaceId, UUID ruleId) {
        access.require(workspaceId);
        return toDto(load(workspaceId, ruleId));
    }

    /**
     * Any member. The payer must be a member, the category must match the type, and a subscription must be an
     * expense. Schedules the first occurrence on or after today and publishes recurring.transaction.created.
     */
    @Override
    @Transactional
    public RecurringTransactionDTO createRule(UUID workspaceId, CreateRecurringTransactionRequest request) {
        Membership caller = access.require(workspaceId);
        UUID payer = request.payerUserId() == null ? caller.userId() : request.payerUserId();
        boolean subscription = Boolean.TRUE.equals(request.subscription());
        if (subscription && request.type() != EntryType.EXPENSE) {
            throw ApiException.badRequest("A subscription must be an expense.");
        }
        if (!subscription && request.reminderDaysBefore() != null) {
            throw ApiException.badRequest("Renewal reminders are for subscriptions.");
        }
        if (request.until() != null && request.until().isBefore(request.startsOn())) {
            throw ApiException.badRequest("A recurring transaction cannot end before it starts.");
        }
        requireCategory(workspaceId, request.categoryId(), request.type());
        access.requireAllMembers(workspaceId, List.of(payer));

        ZoneId zone = zones.zoneOf(workspaceId);
        RecurringTransaction rule = new RecurringTransaction(Ids.newId(), workspaceId, request.type(),
                request.description().strip(), request.amount(), request.currency(), request.categoryId(), payer,
                subscription, request.frequency(), request.interval(), request.startsOn(), request.until(),
                request.reminderDaysBefore(), caller.userId(), clock.instant());
        RecurringSchedule.scheduleFrom(rule, today(zone), zone);
        if (rule.getNextRunOn() == null) {
            throw ApiException.badRequest("This schedule has no occurrences from today on.");
        }
        rule = rules.save(rule);
        events.publish(FinanceEvents.RECURRING_TRANSACTION_CREATED, workspaceId, caller.userId(),
                new FinanceEvents.RecurringTransactionCreated(rule.getId(), rule.getType().name(), rule.getDescription(),
                        Money.format(rule.getAmount()), rule.getCurrency(), rule.getCategoryId(), payer, subscription,
                        recurrence(rule), rule.getNextRunOn()));
        return toDto(rule);
    }

    /**
     * The creator, the payer or an admin. Applies the given fields, reschedules from today (so resuming skips the
     * occurrences missed while paused) and publishes recurring.transaction.updated listing what changed.
     */
    @Override
    @Transactional
    public RecurringTransactionDTO updateRule(UUID workspaceId, UUID ruleId, UpdateRecurringTransactionRequest request) {
        Membership caller = access.require(workspaceId);
        RecurringTransaction rule = load(workspaceId, ruleId);
        requireCanChange(caller, rule);

        UUID categoryId = Boolean.TRUE.equals(request.clearCategory()) ? null
                : request.categoryId() != null ? request.categoryId() : rule.getCategoryId();
        if (request.categoryId() != null) {
            requireCategory(workspaceId, request.categoryId(), rule.getType());
        }
        UUID payer = request.payerUserId() != null ? request.payerUserId() : rule.getPayerUserId();
        if (request.payerUserId() != null) {
            access.requireAllMembers(workspaceId, List.of(payer));
        }
        boolean subscription = request.subscription() != null ? request.subscription() : rule.isSubscription();
        if (subscription && rule.getType() != EntryType.EXPENSE) {
            throw ApiException.badRequest("A subscription must be an expense.");
        }
        LocalDate until = Boolean.TRUE.equals(request.clearUntil()) ? null
                : request.until() != null ? request.until() : rule.getUntil();
        if (until != null && until.isBefore(rule.getStartsOn())) {
            throw ApiException.badRequest("A recurring transaction cannot end before it starts.");
        }
        Integer reminder = Boolean.TRUE.equals(request.clearReminder()) ? null
                : request.reminderDaysBefore() != null ? request.reminderDaysBefore() : rule.getReminderDaysBefore();
        if (!subscription && reminder != null) {
            if (request.reminderDaysBefore() != null) {
                throw ApiException.badRequest("Renewal reminders are for subscriptions.");
            }
            reminder = null;
        }
        String description = request.description() != null ? request.description().strip() : rule.getDescription();
        BigDecimal amount = request.amount() != null ? request.amount() : rule.getAmount();
        boolean paused = request.paused() != null ? request.paused() : rule.isPaused();

        List<String> changed = new ArrayList<>();
        addIfChanged(changed, "description", rule.getDescription(), description);
        if (rule.getAmount().compareTo(amount) != 0) {
            changed.add("amount");
        }
        addIfChanged(changed, "categoryId", rule.getCategoryId(), categoryId);
        addIfChanged(changed, "payerUserId", rule.getPayerUserId(), payer);
        addIfChanged(changed, "subscription", rule.isSubscription(), subscription);
        addIfChanged(changed, "until", rule.getUntil(), until);
        addIfChanged(changed, "reminderDaysBefore", rule.getReminderDaysBefore(), reminder);
        addIfChanged(changed, "paused", rule.isPaused(), paused);
        if (changed.isEmpty()) {
            return toDto(rule);
        }
        ZoneId zone = zones.zoneOf(workspaceId);
        // Never earlier than the occurrence already scheduled, so an edit cannot record the same day twice.
        LocalDate from = rule.getNextRunOn() == null || rule.isPaused() != paused ? today(zone)
                : max(rule.getNextRunOn(), today(zone));
        rule.update(description, amount, categoryId, payer, subscription, until, reminder, paused, clock.instant());
        RecurringSchedule.scheduleFrom(rule, from, zone);
        events.publish(FinanceEvents.RECURRING_TRANSACTION_UPDATED, workspaceId, caller.userId(),
                new FinanceEvents.RecurringTransactionUpdated(ruleId, rule.getDescription(), changed, paused,
                        rule.getNextRunOn()));
        return toDto(rule);
    }

    /** The creator, the payer or an admin. Recorded transactions stay. */
    @Override
    @Transactional
    public void deleteRule(UUID workspaceId, UUID ruleId) {
        Membership caller = access.require(workspaceId);
        RecurringTransaction rule = load(workspaceId, ruleId);
        requireCanChange(caller, rule);
        rules.delete(rule);
        events.publish(FinanceEvents.RECURRING_TRANSACTION_DELETED, workspaceId, caller.userId(),
                new FinanceEvents.RecurringTransactionDeleted(ruleId, rule.getDescription()));
    }

    /** Checks membership, then totals the active subscriptions per currency. */
    @Override
    @Transactional(readOnly = true)
    public SubscriptionSummaryDTO getSubscriptionSummary(UUID workspaceId, int days) {
        access.require(workspaceId);
        if (days < 1 || days > 366) {
            throw ApiException.badRequest("'days' must be between 1 and 366.");
        }
        LocalDate today = today(zones.zoneOf(workspaceId));
        List<RecurringTransaction> active = rules.findByWorkspaceIdAndSubscriptionTrue(workspaceId).stream()
                .filter(r -> !r.isPaused() && r.getNextRunOn() != null)
                .toList();
        Map<String, List<RecurringTransaction>> byCurrency = active.stream()
                .collect(Collectors.groupingBy(RecurringTransaction::getCurrency, TreeMap::new, Collectors.toList()));
        List<SubscriptionSummaryDTO.CurrencyTotal> totals = new ArrayList<>();
        byCurrency.forEach((currency, list) -> {
            BigDecimal yearly = list.stream().map(RecurringSchedule::perYear).reduce(BigDecimal.ZERO, BigDecimal::add);
            totals.add(new SubscriptionSummaryDTO.CurrencyTotal(currency, list.size(),
                    yearly.divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP), yearly.setScale(2, RoundingMode.HALF_UP)));
        });
        List<SubscriptionSummaryDTO.Renewal> upcoming = active.stream()
                .filter(r -> r.getNextRunOn().isBefore(today.plusDays(days)))
                .sorted(Comparator.comparing(RecurringTransaction::getNextRunOn))
                .map(r -> new SubscriptionSummaryDTO.Renewal(r.getId(), r.getDescription(), r.getAmount(),
                        r.getCurrency(), r.getNextRunOn()))
                .toList();
        return new SubscriptionSummaryDTO(totals, days, upcoming);
    }

    /** Loads a rule of this workspace, or 404. */
    private RecurringTransaction load(UUID workspaceId, UUID ruleId) {
        return rules.findByIdAndWorkspaceId(ruleId, workspaceId)
                .orElseThrow(() -> ApiException.notFound("Recurring transaction not found."));
    }

    /** Only the creator, the payer, or an owner or admin may change or delete a rule. */
    private static void requireCanChange(Membership caller, RecurringTransaction rule) {
        if (!caller.userId().equals(rule.getCreatedByUserId()) && !caller.userId().equals(rule.getPayerUserId())
                && !caller.role().isAtLeast(WorkspaceRole.ADMIN)) {
            throw ApiException.forbidden("Only the person who set this up, the payer, or an admin can change it.");
        }
    }

    /** A category, when given, must belong to this workspace and match the type. */
    private void requireCategory(UUID workspaceId, UUID categoryId, EntryType type) {
        if (categoryId == null) {
            return;
        }
        Category category = categories.findByIdAndWorkspaceId(categoryId, workspaceId)
                .orElseThrow(() -> ApiException.badRequest("Unknown category."));
        if (category.getType() != type) {
            throw ApiException.badRequest("The category is for " + category.getType().name().toLowerCase() + ".");
        }
    }

    private LocalDate today(ZoneId zone) {
        return LocalDate.ofInstant(clock.instant(), zone);
    }

    private static LocalDate max(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }

    static FinanceEvents.Recurrence recurrence(RecurringTransaction r) {
        return new FinanceEvents.Recurrence(r.getFrequency().name(), r.getInterval(), r.getStartsOn(), r.getUntil());
    }

    static RecurringTransactionDTO toDto(RecurringTransaction r) {
        return new RecurringTransactionDTO(r.getId(), r.getType(), r.getDescription(), r.getAmount(), r.getCurrency(),
                r.getCategoryId(), r.getPayerUserId(), r.isSubscription(), r.getFrequency(), r.getInterval(),
                r.getStartsOn(), r.getUntil(), r.getNextRunOn(), r.getReminderDaysBefore(), r.isPaused(),
                RecurringSchedule.monthlyCost(r), r.getLastTransactionId(), r.getCreatedByUserId(), r.getCreatedAt());
    }

    private static void addIfChanged(List<String> changed, String field, Object before, Object after) {
        if (!Objects.equals(before, after)) {
            changed.add(field);
        }
    }
}
