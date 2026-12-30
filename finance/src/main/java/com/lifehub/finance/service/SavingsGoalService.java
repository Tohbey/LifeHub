package com.lifehub.finance.service;

import java.util.UUID;

import org.springframework.data.domain.Pageable;

import com.lifehub.finance.model.dto.AddContributionRequest;
import com.lifehub.finance.model.dto.CreateSavingsGoalRequest;
import com.lifehub.finance.model.dto.SavingsContributionDTO;
import com.lifehub.finance.model.dto.SavingsGoalDTO;
import com.lifehub.finance.model.dto.UpdateSavingsGoalRequest;
import com.lifehub.starter.web.PageResponse;

/** Savings goals. Every member can see them, create them and contribute; the creator or an admin changes them. */
public interface SavingsGoalService {

    /** Pages through the workspace's goals. */
    PageResponse<SavingsGoalDTO> getGoals(UUID workspaceId, Pageable pageable);

    /** One goal. */
    SavingsGoalDTO getGoal(UUID workspaceId, UUID goalId);

    /** Creates a goal with nothing saved. */
    SavingsGoalDTO createGoal(UUID workspaceId, CreateSavingsGoalRequest request);

    /** Changes the name, target or date. Lowering the target below what is saved reaches the goal. */
    SavingsGoalDTO updateGoal(UUID workspaceId, UUID goalId, UpdateSavingsGoalRequest request);

    /** Deletes a goal and its contributions. */
    void deleteGoal(UUID workspaceId, UUID goalId);

    /** Pages through a goal's contributions, newest first by default. */
    PageResponse<SavingsContributionDTO> getContributions(UUID workspaceId, UUID goalId, Pageable pageable);

    /** Adds money to a goal (or withdraws it) and returns the goal afterwards. */
    SavingsGoalDTO contribute(UUID workspaceId, UUID goalId, AddContributionRequest request);
}
