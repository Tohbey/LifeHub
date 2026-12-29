--liquibase formatted sql

-- Recurring tasks. Each occurrence is its own task row; completing one creates the next. The rule and the
-- series anchor (the first due time) are copied to every occurrence, so due times are always counted from the
-- anchor in the workspace's timezone and never drift.

--changeset planner:0003-1
ALTER TABLE tasks
    ADD COLUMN recurrence_frequency VARCHAR(10) NULL COMMENT 'DAILY, WEEKLY, MONTHLY or YEARLY; null for a one-off task',
    ADD COLUMN recurrence_interval  INT         NULL COMMENT 'Every N days, weeks, months or years',
    ADD COLUMN recurrence_until     DATE        NULL COMMENT 'Last day (local) an occurrence may be due, or null for no end',
    ADD COLUMN series_anchor_at     DATETIME(6) NULL COMMENT 'Due time of the series'' first occurrence',
    ADD COLUMN next_task_id         BINARY(16)  NULL COMMENT 'The occurrence created when this one was completed';
--rollback ALTER TABLE tasks DROP COLUMN recurrence_frequency, DROP COLUMN recurrence_interval, DROP COLUMN recurrence_until, DROP COLUMN series_anchor_at, DROP COLUMN next_task_id;
