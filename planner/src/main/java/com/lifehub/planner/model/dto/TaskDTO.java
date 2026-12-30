package com.lifehub.planner.model.dto;

import java.time.Instant;
import java.util.UUID;

import com.lifehub.planner.model.entity.TaskStatus;

/**
 * @param recurrence how the task repeats, or null for a one-off task
 * @param nextTaskId the occurrence created when this one was completed, or null
 */
public record TaskDTO(UUID id, String title, String description, UUID assigneeUserId, Instant dueAt,
        TaskStatus status, Instant completedAt, UUID completedByUserId, UUID createdByUserId, Instant createdAt,
        RecurrenceDTO recurrence, UUID nextTaskId) {
}
