package com.lifehub.planner.model.dto;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import com.lifehub.planner.model.entity.TaskStatus;

/**
 * Fields left out are unchanged. {@code unassign} and {@code clearDueAt} remove the assignee and due time.
 * Setting {@code status} to DONE completes the task (and creates the next occurrence of a recurring one); OPEN
 * reopens it. {@code recurrence} replaces the repeat rule, counted from the task's due time, and
 * {@code stopRepeating} makes it a one-off task. Rule changes apply to this occurrence and the ones after it.
 */
public record UpdateTaskRequest(
        @Size(min = 1, max = 200) String title,
        @Size(max = 2000) String description,
        UUID assigneeUserId,
        Boolean unassign,
        Instant dueAt,
        Boolean clearDueAt,
        TaskStatus status,
        @Valid RecurrenceDTO recurrence,
        Boolean stopRepeating) {

    /** A change that leaves the repeat rule alone. */
    public UpdateTaskRequest(String title, String description, UUID assigneeUserId, Boolean unassign, Instant dueAt,
            Boolean clearDueAt, TaskStatus status) {
        this(title, description, assigneeUserId, unassign, dueAt, clearDueAt, status, null, null);
    }
}
