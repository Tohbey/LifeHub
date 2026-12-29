package com.lifehub.planner.mapper;

import com.lifehub.planner.model.dto.RecurrenceDTO;
import com.lifehub.planner.model.dto.TaskDTO;
import com.lifehub.planner.model.entity.Task;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TaskMapper {

    /** Maps a task entity to its DTO. */
    public static TaskDTO toDto(Task t) {
        return new TaskDTO(t.getId(), t.getTitle(), t.getDescription(), t.getAssigneeUserId(), t.getDueAt(),
                t.getStatus(), t.getCompletedAt(), t.getCompletedByUserId(), t.getCreatedByUserId(), t.getCreatedAt(),
                recurrence(t), t.getNextTaskId());
    }

    /** The task's repeat rule as a DTO, or null for a one-off task. */
    public static RecurrenceDTO recurrence(Task t) {
        return t.isRecurring()
                ? new RecurrenceDTO(t.getRecurrenceFrequency(), t.getRecurrenceInterval(), t.getRecurrenceUntil())
                : null;
    }
}
