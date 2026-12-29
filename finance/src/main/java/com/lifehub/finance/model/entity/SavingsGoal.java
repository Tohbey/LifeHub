package com.lifehub.finance.model.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import com.lifehub.starter.persistence.AssignedIdEntity;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Money a workspace is putting aside for something, in one currency. {@code savedAmount} is the sum of the
 * contributions; it is updated with each one while the goal row is locked, so it never disagrees with them.
 */
@Entity
@Table(name = "savings_goals")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SavingsGoal extends AssignedIdEntity {

    /** The workspace it belongs to. */
    @Column(name = "workspace_id", nullable = false, updatable = false)
    private UUID workspaceId;

    /** What it is for, for example "Summer holiday". */
    @Column(name = "name", nullable = false)
    private String name;

    /** How much to save. */
    @Column(name = "target_amount", nullable = false)
    private BigDecimal targetAmount;

    /** How much has been saved so far; never negative. */
    @Column(name = "saved_amount", nullable = false)
    private BigDecimal savedAmount;

    /** ISO 4217 currency of the goal and its contributions. */
    @Column(name = "currency", nullable = false, updatable = false)
    private String currency;

    /** The local day it should be reached by, or null. */
    @Column(name = "target_date")
    private LocalDate targetDate;

    /** When the saved amount first reached the target, or null. */
    @Column(name = "reached_at")
    private Instant reachedAt;

    /** The member who created it. */
    @Column(name = "created_by_user_id", nullable = false, updatable = false)
    private UUID createdByUserId;

    /** When it was created. */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** When it last changed. */
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Creates a goal with nothing saved yet. */
    public SavingsGoal(UUID id, UUID workspaceId, String name, BigDecimal targetAmount, String currency,
            LocalDate targetDate, UUID createdByUserId, Instant now) {
        super(id);
        this.workspaceId = workspaceId;
        this.name = name;
        this.targetAmount = targetAmount;
        this.savedAmount = BigDecimal.ZERO.setScale(2);
        this.currency = currency;
        this.targetDate = targetDate;
        this.createdByUserId = createdByUserId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Replaces the editable fields. */
    public void update(String name, BigDecimal targetAmount, LocalDate targetDate, Instant now) {
        this.name = name;
        this.targetAmount = targetAmount;
        this.targetDate = targetDate;
        this.updatedAt = now;
    }

    /**
     * Adds a contribution (negative to withdraw). Returns true when this is the first time the goal is reached.
     */
    public boolean contribute(BigDecimal amount, Instant now) {
        this.savedAmount = savedAmount.add(amount);
        this.updatedAt = now;
        return markReachedIfDue(now);
    }

    /** Records the first time saved reaches the target. Returns true when it just happened. */
    public boolean markReachedIfDue(Instant now) {
        if (reachedAt == null && savedAmount.compareTo(targetAmount) >= 0) {
            this.reachedAt = now;
            return true;
        }
        return false;
    }
}
