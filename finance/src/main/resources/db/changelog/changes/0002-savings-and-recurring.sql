--liquibase formatted sql

-- Phase 4: savings goals and recurring transactions (subscriptions are recurring expenses flagged as such).
-- Dates without a time are local days in the workspace's timezone. Money is DECIMAL(19,2).

--changeset finance:0002-1
CREATE TABLE savings_goals (
    id                 BINARY(16)    NOT NULL,
    workspace_id       BINARY(16)    NOT NULL,
    name               VARCHAR(100)  NOT NULL,
    target_amount      DECIMAL(19,2) NOT NULL,
    saved_amount       DECIMAL(19,2) NOT NULL COMMENT 'Sum of the contributions, kept up to date with them',
    currency           CHAR(3)       NOT NULL,
    target_date        DATE          NULL,
    reached_at         DATETIME(6)   NULL COMMENT 'When saved first reached the target',
    created_by_user_id BINARY(16)    NOT NULL,
    created_at         DATETIME(6)   NOT NULL,
    updated_at         DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_savings_goals_workspace (workspace_id, created_at)
);
--rollback DROP TABLE savings_goals;

--changeset finance:0002-2
CREATE TABLE savings_contributions (
    id              BINARY(16)    NOT NULL,
    savings_goal_id BINARY(16)    NOT NULL,
    user_id         BINARY(16)    NOT NULL,
    amount          DECIMAL(19,2) NOT NULL COMMENT 'Positive to save, negative to withdraw',
    note            VARCHAR(200)  NULL,
    created_at      DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_savings_contributions_goal (savings_goal_id, created_at),
    CONSTRAINT fk_savings_contributions_goal FOREIGN KEY (savings_goal_id) REFERENCES savings_goals (id)
);
--rollback DROP TABLE savings_contributions;

--changeset finance:0002-3
CREATE TABLE recurring_transactions (
    id                    BINARY(16)    NOT NULL,
    workspace_id          BINARY(16)    NOT NULL,
    type                  VARCHAR(10)   NOT NULL COMMENT 'INCOME or EXPENSE',
    description           VARCHAR(200)  NOT NULL,
    amount                DECIMAL(19,2) NOT NULL,
    currency              CHAR(3)       NOT NULL,
    category_id           BINARY(16)    NULL,
    payer_user_id         BINARY(16)    NOT NULL,
    subscription          BOOLEAN       NOT NULL COMMENT 'Shown in subscription tracking',
    frequency             VARCHAR(10)   NOT NULL COMMENT 'DAILY, WEEKLY, MONTHLY or YEARLY',
    repeat_interval       INT           NOT NULL COMMENT 'Every N days, weeks, months or years',
    starts_on             DATE          NOT NULL COMMENT 'Local day of the first occurrence',
    ends_on               DATE          NULL COMMENT 'Last local day an occurrence may fall on',
    next_run_on           DATE          NULL COMMENT 'Local day of the next occurrence, or null once the series ended',
    next_run_at           DATETIME(6)   NULL COMMENT 'When the next occurrence is recorded (start of next_run_on, local)',
    reminder_days_before  INT           NULL COMMENT 'Days before an occurrence to remind members, or null',
    remind_at             DATETIME(6)   NULL COMMENT 'When the next reminder is due, or null',
    reminder_sent_for     DATE          NULL COMMENT 'The occurrence the last reminder was for',
    paused                BOOLEAN       NOT NULL,
    last_transaction_id   BINARY(16)    NULL,
    created_by_user_id    BINARY(16)    NOT NULL,
    created_at            DATETIME(6)   NOT NULL,
    updated_at            DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_recurring_workspace (workspace_id, subscription, next_run_on),
    INDEX idx_recurring_due (paused, next_run_at),
    INDEX idx_recurring_reminders (paused, remind_at),
    INDEX idx_recurring_category (category_id),
    CONSTRAINT fk_recurring_category FOREIGN KEY (category_id) REFERENCES categories (id)
);
--rollback DROP TABLE recurring_transactions;

--changeset finance:0002-4
ALTER TABLE transactions
    ADD COLUMN recurring_transaction_id BINARY(16) NULL COMMENT 'The rule that recorded it, or null for one entered by hand',
    ADD COLUMN recurring_occurrence_on  DATE       NULL COMMENT 'The occurrence of that rule it records',
    ADD UNIQUE KEY uk_transactions_recurring_occurrence (recurring_transaction_id, recurring_occurrence_on);
--rollback ALTER TABLE transactions DROP INDEX uk_transactions_recurring_occurrence, DROP COLUMN recurring_transaction_id, DROP COLUMN recurring_occurrence_on;
