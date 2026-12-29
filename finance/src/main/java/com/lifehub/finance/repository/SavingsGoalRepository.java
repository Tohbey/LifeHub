package com.lifehub.finance.repository;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import com.lifehub.finance.model.entity.SavingsGoal;

@Repository
public interface SavingsGoalRepository extends JpaRepository<SavingsGoal, UUID> {

    /** Pages through a workspace's goals. */
    Page<SavingsGoal> findByWorkspaceId(UUID workspaceId, Pageable pageable);

    /** Finds a goal only if it belongs to this workspace. */
    Optional<SavingsGoal> findByIdAndWorkspaceId(UUID id, UUID workspaceId);

    /** Same, locked until the transaction ends, so two contributions at once add up correctly. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SavingsGoal> findLockedByIdAndWorkspaceId(UUID id, UUID workspaceId);
}
