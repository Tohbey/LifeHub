package com.lifehub.finance.model.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import com.lifehub.starter.persistence.AssignedIdEntity;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Money a member put into (or took out of) a savings goal. Contributions are never edited. */
@Entity
@Table(name = "savings_contributions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SavingsContribution extends AssignedIdEntity {

    /** The goal it counts towards. */
    @Column(name = "savings_goal_id", nullable = false, updatable = false)
    private UUID savingsGoalId;

    /** The member who added it. */
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    /** Positive to save, negative to withdraw. */
    @Column(name = "amount", nullable = false, updatable = false)
    private BigDecimal amount;

    /** An optional note, for example "Birthday money". */
    @Column(name = "note", updatable = false)
    private String note;

    /** When it was added. */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Records a contribution. */
    public SavingsContribution(UUID id, UUID savingsGoalId, UUID userId, BigDecimal amount, String note, Instant now) {
        super(id);
        this.savingsGoalId = savingsGoalId;
        this.userId = userId;
        this.amount = amount;
        this.note = note;
        this.createdAt = now;
    }
}
