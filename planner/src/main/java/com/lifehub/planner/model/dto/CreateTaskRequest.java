package com.lifehub.planner.model.dto;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * {@code assigneeUserId} must be a member of the workspace. {@code recurrence} makes the task repeat and needs a
 * {@code dueAt}: completing it creates the next occurrence.
 */
public record CreateTaskRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 2000) String description,
        UUID assigneeUserId,
        Instant dueAt,
        @Valid RecurrenceDTO recurrence) {

    /** A one-off task. */
    public CreateTaskRequest(String title, String description, UUID assigneeUserId, Instant dueAt) {
        this(title, description, assigneeUserId, dueAt, null);
    }
}
