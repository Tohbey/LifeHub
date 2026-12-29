package com.lifehub.planner.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.lifehub.planner.mapper.TaskMapper;
import com.lifehub.planner.model.dto.CreateTaskRequest;
import com.lifehub.planner.model.dto.RecurrenceDTO;
import com.lifehub.planner.model.dto.TaskDTO;
import com.lifehub.planner.model.dto.UpdateTaskRequest;
import com.lifehub.planner.model.entity.Task;
import com.lifehub.planner.model.entity.TaskStatus;
import com.lifehub.planner.model.event.PlannerEvents;
import com.lifehub.planner.repository.TaskRepository;
import com.lifehub.starter.events.DomainEventPublisher;
import com.lifehub.starter.id.Ids;
import com.lifehub.starter.membership.Membership;
import com.lifehub.starter.membership.WorkspaceAccess;
import com.lifehub.starter.membership.WorkspaceRole;
import com.lifehub.starter.membership.WorkspaceTimezones;
import com.lifehub.starter.recurrence.RecurrenceCalculator;
import com.lifehub.starter.web.ApiException;
import com.lifehub.starter.web.PageResponse;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
class TaskServiceImpl implements TaskService {

    /** A due time this far in the past is still accepted, so a form opened a moment ago can be saved. */
    static final Duration DUE_GRACE = Duration.ofMinutes(1);

    private final WorkspaceAccess access;
    private final TaskRepository tasks;
    private final DomainEventPublisher events;
    private final WorkspaceTimezones zones;
    private final Clock clock;

    /** Checks membership, then reads one page. */
    @Override
    @Transactional(readOnly = true)
    public PageResponse<TaskDTO> getTasks(UUID workspaceId, TaskStatus status, boolean mine, Pageable pageable) {
        Membership caller = access.require(workspaceId);
        return PageResponse.of(tasks.search(workspaceId, status, mine ? caller.userId() : null, pageable),
                TaskMapper::toDto);
    }

    /** Checks membership, then loads the task from this workspace only. */
    @Override
    @Transactional(readOnly = true)
    public TaskDTO getTask(UUID workspaceId, UUID taskId) {
        access.require(workspaceId);
        return TaskMapper.toDto(load(workspaceId, taskId));
    }

    /** Checks the caller and the assignee are members, saves, and publishes the events. */
    @Override
    @Transactional
    public TaskDTO createTask(UUID workspaceId, CreateTaskRequest request) {
        Membership caller = access.require(workspaceId);
        requireMember(workspaceId, request.assigneeUserId());
        requireNotPast(request.dueAt());
        requireValidRecurrence(request.recurrence(), request.dueAt(), workspaceId);
        Instant now = clock.instant();
        Task task = new Task(Ids.newId(), workspaceId, request.title().strip(), blankToNull(request.description()),
                request.assigneeUserId(), request.dueAt(), caller.userId(), now);
        if (request.recurrence() != null) {
            task.repeat(request.recurrence().frequency(), request.recurrence().interval(), request.recurrence().until(),
                    request.dueAt(), now);
        }
        task = tasks.save(task);
        publishCreated(task, caller.userId(), null);
        return TaskMapper.toDto(task);
    }

    /** Applies the given changes; a new assignee must be a member. */
    @Override
    @Transactional
    public TaskDTO updateTask(UUID workspaceId, UUID taskId, UpdateTaskRequest request) {
        Membership caller = access.require(workspaceId);
        Task task = load(workspaceId, taskId);
        Instant now = clock.instant();

        if (request.title() != null || request.description() != null) {
            task.describe(request.title() != null ? request.title().strip() : task.getTitle(),
                    request.description() != null ? blankToNull(request.description()) : task.getDescription(), now);
        }
        Instant dueBefore = task.getDueAt();
        if (Boolean.TRUE.equals(request.clearDueAt()) || request.dueAt() != null) {
            if (request.dueAt() != null && !request.dueAt().equals(task.getDueAt())) {
                requireNotPast(request.dueAt());
            }
            task.reschedule(Boolean.TRUE.equals(request.clearDueAt()) ? null : request.dueAt(), now);
        }
        applyRecurrence(workspaceId, task, request, dueBefore, now);
        UUID previousAssignee = task.getAssigneeUserId();
        UUID newAssignee = Boolean.TRUE.equals(request.unassign()) ? null
                : request.assigneeUserId() != null ? request.assigneeUserId() : previousAssignee;
        if (!Objects.equals(previousAssignee, newAssignee)) {
            requireMember(workspaceId, newAssignee);
            task.assign(newAssignee, now);
            if (newAssignee != null) {
                events.publish(PlannerEvents.TASK_ASSIGNED, workspaceId, caller.userId(), new PlannerEvents.TaskAssigned(
                        task.getId(), task.getTitle(), newAssignee, previousAssignee, task.getDueAt()));
            }
        }
        if (request.status() == TaskStatus.DONE && task.getStatus() == TaskStatus.OPEN) {
            task.complete(caller.userId(), now);
            events.publish(PlannerEvents.TASK_COMPLETED, workspaceId, caller.userId(),
                    new PlannerEvents.TaskCompleted(task.getId(), task.getTitle(), caller.userId()));
            createNextOccurrence(task, caller.userId(), now);
        } else if (request.status() == TaskStatus.OPEN && task.getStatus() == TaskStatus.DONE) {
            task.reopen(now);
        }
        return TaskMapper.toDto(task);
    }

    /** Checks the caller created it or is an owner or admin, then deletes it and publishes task.deleted. */
    @Override
    @Transactional
    public void deleteTask(UUID workspaceId, UUID taskId) {
        Membership caller = access.require(workspaceId);
        Task task = load(workspaceId, taskId);
        if (!caller.userId().equals(task.getCreatedByUserId()) && !caller.role().isAtLeast(WorkspaceRole.ADMIN)) {
            throw ApiException.forbidden("Only the person who created this task, or an admin, can delete it.");
        }
        tasks.delete(task);
        events.publish(PlannerEvents.TASK_DELETED, workspaceId, caller.userId(),
                new PlannerEvents.TaskDeleted(task.getId(), task.getTitle()));
    }

    /**
     * Replaces or removes the repeat rule. A new rule is counted from the task's (possibly new) due time; moving the
     * due time of a recurring task moves the series with it.
     */
    private void applyRecurrence(UUID workspaceId, Task task, UpdateTaskRequest request, Instant dueBefore,
            Instant now) {
        RecurrenceDTO before = TaskMapper.recurrence(task);
        RecurrenceDTO after = Boolean.TRUE.equals(request.stopRepeating()) ? null
                : request.recurrence() != null ? request.recurrence() : before;
        if (after == null) {
            if (before != null) {
                task.repeat(null, null, null, null, now);
            }
            return;
        }
        boolean dueMoved = !Objects.equals(task.getDueAt(), dueBefore);
        if (!after.equals(before) || dueMoved) {
            requireValidRecurrence(after, task.getDueAt(), workspaceId);
            task.repeat(after.frequency(), after.interval(), after.until(), task.getDueAt(), now);
        }
    }

    /**
     * Creates the next occurrence of a recurring task, due on the series' first step after the later of this
     * occurrence's due time and now: finishing a chore late does not leave a backlog of missed occurrences. Does
     * nothing for a one-off task, a series that has ended, or an occurrence that already has a successor (completed,
     * reopened and completed again).
     */
    private void createNextOccurrence(Task done, UUID actorUserId, Instant now) {
        if (!done.isRecurring() || done.getNextTaskId() != null || done.getDueAt() == null) {
            return;
        }
        Instant after = done.getDueAt().isAfter(now) ? done.getDueAt() : now;
        RecurrenceCalculator.Rule rule = new RecurrenceCalculator.Rule(done.getRecurrenceFrequency(),
                done.getRecurrenceInterval(), done.getRecurrenceUntil());
        RecurrenceCalculator.nextStartAfter(done.getSeriesAnchorAt(), rule, zones.zoneOf(done.getWorkspaceId()), after)
                .ifPresent(due -> {
                    Task next = new Task(Ids.newId(), done.getWorkspaceId(), done.getTitle(), done.getDescription(),
                            done.getAssigneeUserId(), due, actorUserId, now);
                    next.repeat(done.getRecurrenceFrequency(), done.getRecurrenceInterval(), done.getRecurrenceUntil(),
                            done.getSeriesAnchorAt(), now);
                    next = tasks.save(next);
                    done.linkNext(next.getId());
                    publishCreated(next, actorUserId, done.getId());
                });
    }

    /** Publishes task.created, and task.assigned when the task has an assignee. */
    private void publishCreated(Task task, UUID actorUserId, UUID previousTaskId) {
        events.publish(PlannerEvents.TASK_CREATED, task.getWorkspaceId(), actorUserId,
                new PlannerEvents.TaskCreated(task.getId(), task.getTitle(), task.getAssigneeUserId(), task.getDueAt(),
                        TaskMapper.recurrence(task), previousTaskId));
        if (task.getAssigneeUserId() != null) {
            events.publish(PlannerEvents.TASK_ASSIGNED, task.getWorkspaceId(), actorUserId,
                    new PlannerEvents.TaskAssigned(task.getId(), task.getTitle(), task.getAssigneeUserId(), null,
                            task.getDueAt()));
        }
    }

    /** A repeating task needs a due time, and its last day cannot be before its first due day. */
    private void requireValidRecurrence(RecurrenceDTO recurrence, Instant dueAt, UUID workspaceId) {
        if (recurrence == null) {
            return;
        }
        if (dueAt == null) {
            throw ApiException.badRequest("A repeating task needs a due date.");
        }
        ZoneId zone = zones.zoneOf(workspaceId);
        if (recurrence.until() != null && recurrence.until().isBefore(LocalDate.ofInstant(dueAt, zone))) {
            throw ApiException.badRequest("A repeating task cannot end before it is first due.");
        }
    }

    /** Loads a task of this workspace, or 404. */
    private Task load(UUID workspaceId, UUID taskId) {
        return tasks.findByIdAndWorkspaceId(taskId, workspaceId)
                .orElseThrow(() -> ApiException.notFound("Task not found."));
    }

    /** An assignee, when given, must be an active member. */
    private void requireMember(UUID workspaceId, UUID userId) {
        if (userId != null) {
            access.requireAllMembers(workspaceId, List.of(userId));
        }
    }

    /** A new due time must not be in the past (a minute of grace allowed). */
    private void requireNotPast(Instant dueAt) {
        if (dueAt != null && dueAt.isBefore(clock.instant().minus(DUE_GRACE))) {
            throw ApiException.badRequest("The due date cannot be in the past.");
        }
    }

    /** Null for a blank string, otherwise the stripped string. */
    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
