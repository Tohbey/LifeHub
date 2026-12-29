package com.lifehub.finance.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.lifehub.finance.model.dto.AddContributionRequest;
import com.lifehub.finance.model.dto.CreateSavingsGoalRequest;
import com.lifehub.finance.model.dto.SavingsContributionDTO;
import com.lifehub.finance.model.dto.SavingsGoalDTO;
import com.lifehub.finance.model.dto.UpdateSavingsGoalRequest;
import com.lifehub.finance.model.entity.SavingsContribution;
import com.lifehub.finance.model.entity.SavingsGoal;
import com.lifehub.finance.model.event.FinanceEvents;
import com.lifehub.finance.repository.SavingsContributionRepository;
import com.lifehub.finance.repository.SavingsGoalRepository;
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
class SavingsGoalServiceImpl implements SavingsGoalService {

    private final WorkspaceAccess access;
    private final SavingsGoalRepository goals;
    private final SavingsContributionRepository contributions;
    private final DomainEventPublisher events;
    private final WorkspaceTimezones zones;
    private final Clock clock;

    /** Checks membership, then reads one page. */
    @Override
    @Transactional(readOnly = true)
    public PageResponse<SavingsGoalDTO> getGoals(UUID workspaceId, Pageable pageable) {
        access.require(workspaceId);
        LocalDate today = today(workspaceId);
        return PageResponse.of(goals.findByWorkspaceId(workspaceId, pageable), g -> toDto(g, today));
    }

    /** Checks membership, then loads the goal from this workspace only. */
    @Override
    @Transactional(readOnly = true)
    public SavingsGoalDTO getGoal(UUID workspaceId, UUID goalId) {
        access.require(workspaceId);
        return toDto(load(workspaceId, goalId), today(workspaceId));
    }

    /** Any member may create a goal; the target date cannot be in the past. */
    @Override
    @Transactional
    public SavingsGoalDTO createGoal(UUID workspaceId, CreateSavingsGoalRequest request) {
        Membership caller = access.require(workspaceId);
        LocalDate today = today(workspaceId);
        requireNotPast(request.targetDate(), today);
        SavingsGoal goal = goals.save(new SavingsGoal(Ids.newId(), workspaceId, request.name().strip(),
                request.targetAmount(), request.currency(), request.targetDate(), caller.userId(), clock.instant()));
        events.publish(FinanceEvents.SAVINGS_GOAL_CREATED, workspaceId, caller.userId(),
                new FinanceEvents.SavingsGoalCreated(goal.getId(), goal.getName(), Money.format(goal.getTargetAmount()),
                        goal.getCurrency(), goal.getTargetDate()));
        return toDto(goal, today);
    }

    /** The creator or an admin; a lower target can reach the goal, which is announced. */
    @Override
    @Transactional
    public SavingsGoalDTO updateGoal(UUID workspaceId, UUID goalId, UpdateSavingsGoalRequest request) {
        Membership caller = access.require(workspaceId);
        SavingsGoal goal = loadLocked(workspaceId, goalId);
        requireCanChange(caller, goal);
        LocalDate today = today(workspaceId);
        LocalDate targetDate = Boolean.TRUE.equals(request.clearTargetDate()) ? null
                : request.targetDate() != null ? request.targetDate() : goal.getTargetDate();
        if (request.targetDate() != null && !request.targetDate().equals(goal.getTargetDate())) {
            requireNotPast(request.targetDate(), today);
        }
        Instant now = clock.instant();
        goal.update(request.name() != null ? request.name().strip() : goal.getName(),
                request.targetAmount() != null ? request.targetAmount() : goal.getTargetAmount(), targetDate, now);
        if (goal.markReachedIfDue(now)) {
            publishReached(goal, caller.userId());
        }
        return toDto(goal, today);
    }

    /** The creator or an admin; contributions go with it. */
    @Override
    @Transactional
    public void deleteGoal(UUID workspaceId, UUID goalId) {
        Membership caller = access.require(workspaceId);
        SavingsGoal goal = loadLocked(workspaceId, goalId);
        requireCanChange(caller, goal);
        contributions.deleteBySavingsGoalId(goalId);
        goals.delete(goal);
        events.publish(FinanceEvents.SAVINGS_GOAL_DELETED, workspaceId, caller.userId(),
                new FinanceEvents.SavingsGoalDeleted(goalId, goal.getName()));
    }

    /** Checks membership and that the goal is in this workspace, then reads one page. */
    @Override
    @Transactional(readOnly = true)
    public PageResponse<SavingsContributionDTO> getContributions(UUID workspaceId, UUID goalId, Pageable pageable) {
        access.require(workspaceId);
        load(workspaceId, goalId);
        return PageResponse.of(contributions.findBySavingsGoalId(goalId, pageable),
                c -> new SavingsContributionDTO(c.getId(), c.getUserId(), c.getAmount(), c.getNote(), c.getCreatedAt()));
    }

    /**
     * Any member; the goal row is locked so concurrent contributions add up. A withdrawal cannot take more than is
     * saved. Publishes the contribution, and savings.goal.reached the first time the target is met.
     */
    @Override
    @Transactional
    public SavingsGoalDTO contribute(UUID workspaceId, UUID goalId, AddContributionRequest request) {
        Membership caller = access.require(workspaceId);
        if (request.amount().signum() == 0) {
            throw ApiException.badRequest("The amount cannot be zero.");
        }
        SavingsGoal goal = loadLocked(workspaceId, goalId);
        if (goal.getSavedAmount().add(request.amount()).signum() < 0) {
            throw ApiException.badRequest("You cannot withdraw more than has been saved.");
        }
        Instant now = clock.instant();
        BigDecimal amount = request.amount().setScale(2);
        SavingsContribution contribution = contributions.save(new SavingsContribution(Ids.newId(), goalId,
                caller.userId(), amount, blankToNull(request.note()), now));
        boolean reached = goal.contribute(amount, now);
        events.publish(FinanceEvents.SAVINGS_CONTRIBUTION_ADDED, workspaceId, caller.userId(),
                new FinanceEvents.SavingsContributionAdded(goalId, goal.getName(), contribution.getId(),
                        Money.format(amount), Money.format(goal.getSavedAmount()), Money.format(goal.getTargetAmount()),
                        goal.getCurrency()));
        if (reached) {
            publishReached(goal, caller.userId());
        }
        return toDto(goal, today(workspaceId));
    }

    private void publishReached(SavingsGoal goal, UUID actorUserId) {
        events.publish(FinanceEvents.SAVINGS_GOAL_REACHED, goal.getWorkspaceId(), actorUserId,
                new FinanceEvents.SavingsGoalReached(goal.getId(), goal.getName(), Money.format(goal.getSavedAmount()),
                        Money.format(goal.getTargetAmount()), goal.getCurrency()));
    }

    /** Loads a goal of this workspace, or 404. */
    private SavingsGoal load(UUID workspaceId, UUID goalId) {
        return goals.findByIdAndWorkspaceId(goalId, workspaceId)
                .orElseThrow(() -> ApiException.notFound("Savings goal not found."));
    }

    /** Loads and locks a goal of this workspace, or 404. */
    private SavingsGoal loadLocked(UUID workspaceId, UUID goalId) {
        return goals.findLockedByIdAndWorkspaceId(goalId, workspaceId)
                .orElseThrow(() -> ApiException.notFound("Savings goal not found."));
    }

    /** Only the creator or an owner or admin may change or delete a goal. */
    private static void requireCanChange(Membership caller, SavingsGoal goal) {
        if (!caller.userId().equals(goal.getCreatedByUserId()) && !caller.role().isAtLeast(WorkspaceRole.ADMIN)) {
            throw ApiException.forbidden("Only the person who created this goal, or an admin, can change it.");
        }
    }

    private static void requireNotPast(LocalDate targetDate, LocalDate today) {
        if (targetDate != null && targetDate.isBefore(today)) {
            throw ApiException.badRequest("The target date cannot be in the past.");
        }
    }

    private LocalDate today(UUID workspaceId) {
        return LocalDate.ofInstant(clock.instant(), zones.zoneOf(workspaceId));
    }

    private static SavingsGoalDTO toDto(SavingsGoal g, LocalDate today) {
        BigDecimal remaining = SavingsMath.remaining(g.getTargetAmount(), g.getSavedAmount());
        return new SavingsGoalDTO(g.getId(), g.getName(), g.getTargetAmount(), g.getSavedAmount(), remaining,
                g.getCurrency(), g.getTargetDate(), SavingsMath.percent(g.getTargetAmount(), g.getSavedAmount()),
                SavingsMath.monthlyNeeded(remaining, g.getTargetDate(), today), g.getReachedAt(),
                g.getCreatedByUserId(), g.getCreatedAt());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
