package com.lifehub.planner.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.lifehub.planner.model.dto.CreateTaskRequest;
import com.lifehub.planner.model.dto.RecurrenceDTO;
import com.lifehub.planner.model.dto.TaskDTO;
import com.lifehub.planner.model.dto.UpdateTaskRequest;
import com.lifehub.planner.model.entity.Task;
import com.lifehub.planner.model.entity.TaskStatus;
import com.lifehub.planner.model.event.PlannerEvents;
import com.lifehub.planner.repository.TaskRepository;
import com.lifehub.starter.events.DomainEventPublisher;
import com.lifehub.starter.membership.Membership;
import com.lifehub.starter.membership.WorkspaceAccess;
import com.lifehub.starter.membership.WorkspaceRole;
import com.lifehub.starter.membership.WorkspaceTimezones;
import com.lifehub.starter.recurrence.Frequency;
import com.lifehub.starter.web.ApiException;

class TaskServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-11-18T10:00:00Z");

    private final WorkspaceAccess access = mock(WorkspaceAccess.class);
    private final TaskRepository tasks = mock(TaskRepository.class);
    private final DomainEventPublisher events = mock(DomainEventPublisher.class);
    private final WorkspaceTimezones zones = mock(WorkspaceTimezones.class);
    private final TaskServiceImpl service = new TaskServiceImpl(access, tasks, events, zones,
            Clock.fixed(NOW, ZoneOffset.UTC));
    private final UUID workspace = UUID.randomUUID();
    private final UUID me = UUID.randomUUID();

    @BeforeEach
    void member() {
        when(access.require(workspace)).thenReturn(new Membership(workspace, me, WorkspaceRole.MEMBER));
        when(tasks.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));
        when(zones.zoneOf(workspace)).thenReturn(ZoneId.of("Europe/London"));
    }

    @Test
    void aNewTaskCannotBeDueInThePast() {
        assertThatThrownBy(() -> service.createTask(workspace, new CreateTaskRequest("Bins", null, null, NOW.minusSeconds(3600))))
                .isInstanceOf(ApiException.class)
                .hasMessage("The due date cannot be in the past.");
        verify(tasks, never()).save(any());
    }

    @Test
    void dueNowOrLaterIsFineAndAMinuteOfGraceIsAllowed() {
        assertThat(service.createTask(workspace, new CreateTaskRequest("Bins", null, null, NOW.plusSeconds(3600))).dueAt())
                .isEqualTo(NOW.plusSeconds(3600));
        assertThat(service.createTask(workspace, new CreateTaskRequest("Bins", null, null, NOW.minusSeconds(30))).dueAt())
                .isEqualTo(NOW.minusSeconds(30));
        assertThat(service.createTask(workspace, new CreateTaskRequest("Bins", null, null, null)).dueAt()).isNull();
    }

    @Test
    void anOverdueTaskCanStillBeEditedButNotMovedIntoThePast() {
        Task overdue = new Task(UUID.randomUUID(), workspace, "Bins", null, null, NOW.minusSeconds(86400), me, NOW.minusSeconds(90000));
        when(tasks.findByIdAndWorkspaceId(overdue.getId(), workspace)).thenReturn(Optional.of(overdue));

        assertThat(service.updateTask(workspace, overdue.getId(), new UpdateTaskRequest("Bins out", null, null, null,
                overdue.getDueAt(), null, null)).title()).isEqualTo("Bins out");
        assertThatThrownBy(() -> service.updateTask(workspace, overdue.getId(), new UpdateTaskRequest(null, null, null, null,
                NOW.minusSeconds(7200), null, null))).hasMessage("The due date cannot be in the past.");
    }

    @Test
    void aRepeatingTaskNeedsADueDate() {
        assertThatThrownBy(() -> service.createTask(workspace, new CreateTaskRequest("Bins", null, null, null,
                new RecurrenceDTO(Frequency.WEEKLY, 1, null))))
                .hasMessage("A repeating task needs a due date.");
    }

    @Test
    void completingARecurringTaskEarlyCreatesTheNextOccurrenceOnce() {
        Instant due = Instant.parse("2026-11-19T18:00:00Z");
        TaskDTO created = service.createTask(workspace, new CreateTaskRequest("Bins", null, me, due,
                new RecurrenceDTO(Frequency.WEEKLY, 1, null)));
        Task task = stored(created);

        service.updateTask(workspace, task.getId(), done());

        var saved = org.mockito.ArgumentCaptor.forClass(Task.class);
        verify(tasks, times(2)).save(saved.capture());
        Task next = saved.getAllValues().get(1);
        assertThat(next.getDueAt()).isEqualTo(Instant.parse("2026-11-26T18:00:00Z"));
        assertThat(next.getAssigneeUserId()).isEqualTo(me);
        assertThat(next.getSeriesAnchorAt()).isEqualTo(due);
        assertThat(task.getNextTaskId()).isEqualTo(next.getId());
        verify(events).publish(eq(PlannerEvents.TASK_CREATED), eq(workspace), eq(me),
                eq(new PlannerEvents.TaskCreated(next.getId(), "Bins", me, next.getDueAt(),
                        new RecurrenceDTO(Frequency.WEEKLY, 1, null), task.getId())));

        // Reopened and completed again: no second successor.
        service.updateTask(workspace, task.getId(), new UpdateTaskRequest(null, null, null, null, null, null, TaskStatus.OPEN));
        service.updateTask(workspace, task.getId(), done());
        verify(tasks, times(2)).save(any(Task.class));
    }

    @Test
    void completingLateSkipsMissedOccurrencesAndKeepsTheLocalTime() {
        // Weekly, first due on a Monday at 18:00 London time (summer), done three weeks late in November (winter).
        Task task = new Task(UUID.randomUUID(), workspace, "Bins", null, null, Instant.parse("2026-10-19T17:00:00Z"), me,
                Instant.parse("2026-10-01T10:00:00Z"));
        task.repeat(Frequency.WEEKLY, 1, null, task.getDueAt(), task.getCreatedAt());
        when(tasks.findByIdAndWorkspaceId(task.getId(), workspace)).thenReturn(Optional.of(task));

        service.updateTask(workspace, task.getId(), done());

        var saved = org.mockito.ArgumentCaptor.forClass(Task.class);
        verify(tasks).save(saved.capture());
        // NOW is Wednesday 18 November; the next Monday 18:00 London (GMT) is the 23rd.
        assertThat(saved.getValue().getDueAt()).isEqualTo(Instant.parse("2026-11-23T18:00:00Z"));
    }

    @Test
    void aSeriesPastItsLastDayCreatesNothing() {
        Task task = new Task(UUID.randomUUID(), workspace, "Bins", null, null, NOW.plusSeconds(3600), me, NOW);
        task.repeat(Frequency.WEEKLY, 1, LocalDate.of(2026, 11, 20), task.getDueAt(), NOW);
        when(tasks.findByIdAndWorkspaceId(task.getId(), workspace)).thenReturn(Optional.of(task));

        service.updateTask(workspace, task.getId(), done());

        verify(tasks, never()).save(any());
        assertThat(task.getNextTaskId()).isNull();
    }

    @Test
    void stopRepeatingMakesItAOneOffTask() {
        Task task = new Task(UUID.randomUUID(), workspace, "Bins", null, null, NOW.plusSeconds(3600), me, NOW);
        task.repeat(Frequency.DAILY, 1, null, task.getDueAt(), NOW);
        when(tasks.findByIdAndWorkspaceId(task.getId(), workspace)).thenReturn(Optional.of(task));

        TaskDTO dto = service.updateTask(workspace, task.getId(),
                new UpdateTaskRequest(null, null, null, null, null, null, null, null, true));

        assertThat(dto.recurrence()).isNull();
        assertThat(task.getSeriesAnchorAt()).isNull();
    }

    /** Makes the repository find the task the service just saved. */
    private Task stored(TaskDTO dto) {
        var saved = org.mockito.ArgumentCaptor.forClass(Task.class);
        verify(tasks).save(saved.capture());
        Task task = saved.getValue();
        when(tasks.findByIdAndWorkspaceId(dto.id(), workspace)).thenReturn(Optional.of(task));
        return task;
    }

    private static UpdateTaskRequest done() {
        return new UpdateTaskRequest(null, null, null, null, null, null, TaskStatus.DONE);
    }
}
