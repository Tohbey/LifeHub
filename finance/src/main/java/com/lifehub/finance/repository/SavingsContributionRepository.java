package com.lifehub.finance.repository;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import com.lifehub.finance.model.entity.SavingsContribution;

@Repository
public interface SavingsContributionRepository extends JpaRepository<SavingsContribution, UUID> {

    /** Pages through a goal's contributions. */
    Page<SavingsContribution> findBySavingsGoalId(UUID savingsGoalId, Pageable pageable);

    /** Removes a goal's contributions, before the goal itself is deleted. */
    @Modifying
    @Query("delete from SavingsContribution c where c.savingsGoalId = :savingsGoalId")
    void deleteBySavingsGoalId(UUID savingsGoalId);
}
