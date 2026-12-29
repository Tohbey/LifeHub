package com.lifehub.finance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.lifehub.finance.model.dto.AddContributionRequest;
import com.lifehub.finance.model.dto.UpdateSavingsGoalRequest;
import com.lifehub.finance.model.entity.SavingsContribution;
import com.lifehub.finance.model.entity.SavingsGoal;
import com.lifehub.finance.model.event.FinanceEvents;
import com.lifehub.finance.repository.SavingsContributionRepository;
import com.lifehub.finance.repository.SavingsGoalRepository;
import com.lifehub.starter.events.DomainEventPublisher;
import com.lifehub.starter.membership.Membership;
import com.lifehub.starter.membership.WorkspaceAccess;
import com.lifehub.starter.membership.WorkspaceRole;
import com.lifehub.starter.membership.WorkspaceTimezones;
import com.lifehub.starter.web.ApiException;

class SavingsGoalServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-11-22T10:00:00Z");

    private final WorkspaceAccess access = mock(WorkspaceAccess.class);
    private final SavingsGoalRepository goals = mock(SavingsGoalRepository.class);
    private final SavingsContributionRepository contributions = mock(SavingsContributionRepository.class);
    private final DomainEventPublisher events = mock(DomainEventPublisher.class);
    private final WorkspaceTimezones zones = mock(WorkspaceTimezones.class);
    private final SavingsGoalServiceImpl service = new SavingsGoalServiceImpl(access, goals, contributions, events,
            zones, Clock.fixed(NOW, ZoneOffset.UTC));
    private final UUID workspace = UUID.randomUUID();
    private final UUID me = UUID.randomUUID();
    private SavingsGoal goal;

    @BeforeEach
    void setUp() {
        when(access.require(workspace)).thenReturn(new Membership(workspace, me, WorkspaceRole.MEMBER));
        when(zones.zoneOf(workspace)).thenReturn(ZoneId.of("Europe/London"));
        when(contributions.save(any(SavingsContribution.class))).thenAnswer(inv -> inv.getArgument(0));
        goal = new SavingsGoal(UUID.randomUUID(), workspace, "Holiday", new BigDecimal("500.00"), "GBP", null,
                UUID.randomUUID(), NOW);
        when(goals.findLockedByIdAndWorkspaceId(goal.getId(), workspace)).thenReturn(Optional.of(goal));
    }

    @Test
    void reachingTheTargetIsAnnouncedOnceOnly() {
        assertThat(service.contribute(workspace, goal.getId(), new AddContributionRequest(new BigDecimal("400"), null))
                .percent()).isEqualTo(80);
        assertThat(service.contribute(workspace, goal.getId(), new AddContributionRequest(new BigDecimal("150"), "Bonus"))
                .reachedAt()).isEqualTo(NOW);
        service.contribute(workspace, goal.getId(), new AddContributionRequest(new BigDecimal("-100"), null));
        service.contribute(workspace, goal.getId(), new AddContributionRequest(new BigDecimal("100"), null));

        verify(events, times(1)).publish(eq(FinanceEvents.SAVINGS_GOAL_REACHED), eq(workspace), eq(me), any());
        verify(events, times(4)).publish(eq(FinanceEvents.SAVINGS_CONTRIBUTION_ADDED), eq(workspace), eq(me), any());
        assertThat(goal.getSavedAmount()).isEqualByComparingTo("550.00");
    }

    @Test
    void youCannotWithdrawMoreThanIsSavedOrAddNothing() {
        service.contribute(workspace, goal.getId(), new AddContributionRequest(new BigDecimal("50"), null));
        assertThatThrownBy(() -> service.contribute(workspace, goal.getId(),
                new AddContributionRequest(new BigDecimal("-50.01"), null)))
                .isInstanceOf(ApiException.class).hasMessage("You cannot withdraw more than has been saved.");
        assertThatThrownBy(() -> service.contribute(workspace, goal.getId(),
                new AddContributionRequest(BigDecimal.ZERO, null))).hasMessage("The amount cannot be zero.");
        assertThat(goal.getSavedAmount()).isEqualByComparingTo("50.00");
    }

    @Test
    void onlyTheCreatorOrAnAdminCanChangeAGoal() {
        assertThatThrownBy(() -> service.updateGoal(workspace, goal.getId(),
                new UpdateSavingsGoalRequest("Trip", null, null, null)))
                .isInstanceOf(ApiException.class)
                .hasMessage("Only the person who created this goal, or an admin, can change it.");
        verify(events, never()).publish(any(), any(), any(), any());
    }

    @Test
    void loweringTheTargetBelowWhatIsSavedReachesTheGoal() {
        when(access.require(workspace)).thenReturn(new Membership(workspace, me, WorkspaceRole.ADMIN));
        service.contribute(workspace, goal.getId(), new AddContributionRequest(new BigDecimal("300"), null));

        service.updateGoal(workspace, goal.getId(), new UpdateSavingsGoalRequest(null, new BigDecimal("250"), null, null));

        verify(events).publish(eq(FinanceEvents.SAVINGS_GOAL_REACHED), eq(workspace), eq(me), any());
    }
}
