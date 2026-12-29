package com.lifehub.finance.controller;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.lifehub.finance.model.dto.AddContributionRequest;
import com.lifehub.finance.model.dto.CreateSavingsGoalRequest;
import com.lifehub.finance.model.dto.SavingsContributionDTO;
import com.lifehub.finance.model.dto.SavingsGoalDTO;
import com.lifehub.finance.model.dto.UpdateSavingsGoalRequest;
import com.lifehub.finance.service.SavingsGoalService;
import com.lifehub.starter.web.PageResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@Tag(name = "Savings goals", description = "Money put aside towards a target, with contributions from members.")
@RequestMapping("/api/v1/workspaces/{workspaceId}/savings-goals")
@RequiredArgsConstructor
class SavingsGoalController {

    private final SavingsGoalService savingsGoalService;

    /** GET /api/v1/workspaces/{id}/savings-goals: the workspace's goals with their progress. */
    @Operation(summary = "List savings goals",
            description = "Each goal with what is saved, what remains and, with a target date, what to save a month.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "One page of goals"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid access token",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Workspace not found, or you are not a member of it",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "503",
                    description = "Membership could not be checked right now; try again shortly",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping
    PageResponse<SavingsGoalDTO> getGoals(@PathVariable UUID workspaceId,
            @PageableDefault(sort = "createdAt") Pageable pageable) {
        return savingsGoalService.getGoals(workspaceId, pageable);
    }

    /** GET /api/v1/workspaces/{id}/savings-goals/{goalId}: one goal. */
    @Operation(summary = "Get a savings goal")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "The goal",
                    content = @Content(schema = @Schema(implementation = SavingsGoalDTO.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid access token",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Goal or workspace not found",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/{goalId}")
    SavingsGoalDTO getGoal(@PathVariable UUID workspaceId, @PathVariable UUID goalId) {
        return savingsGoalService.getGoal(workspaceId, goalId);
    }

    /** POST /api/v1/workspaces/{id}/savings-goals: creates a goal. Any member. */
    @Operation(summary = "Create a savings goal",
            description = "A target amount in one currency, optionally by a date. Any member can create one.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Goal created",
                    content = @Content(schema = @Schema(implementation = SavingsGoalDTO.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request, or a target date in the past",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid access token",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Workspace not found, or you are not a member of it",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    SavingsGoalDTO createGoal(@PathVariable UUID workspaceId, @Valid @RequestBody CreateSavingsGoalRequest request) {
        return savingsGoalService.createGoal(workspaceId, request);
    }

    /** PATCH /api/v1/workspaces/{id}/savings-goals/{goalId}: changes a goal. Creator or admin. */
    @Operation(summary = "Change a savings goal",
            description = "Name, target amount or target date. The creator, an owner or an admin only.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Goal changed",
                    content = @Content(schema = @Schema(implementation = SavingsGoalDTO.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request, or a target date in the past",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid access token",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Only the creator or an admin can change it",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Goal or workspace not found",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PatchMapping("/{goalId}")
    SavingsGoalDTO updateGoal(@PathVariable UUID workspaceId, @PathVariable UUID goalId,
            @Valid @RequestBody UpdateSavingsGoalRequest request) {
        return savingsGoalService.updateGoal(workspaceId, goalId, request);
    }

    /** DELETE /api/v1/workspaces/{id}/savings-goals/{goalId}: deletes a goal and its contributions. */
    @Operation(summary = "Delete a savings goal",
            description = "Deletes the goal and its contributions. The creator, an owner or an admin only.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "204", description = "Goal deleted", content = @Content),
            @ApiResponse(responseCode = "401", description = "Missing or invalid access token",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Only the creator or an admin can delete it",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Goal or workspace not found",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @DeleteMapping("/{goalId}")
    ResponseEntity<Void> deleteGoal(@PathVariable UUID workspaceId, @PathVariable UUID goalId) {
        savingsGoalService.deleteGoal(workspaceId, goalId);
        return ResponseEntity.noContent().build();
    }

    /** GET /api/v1/workspaces/{id}/savings-goals/{goalId}/contributions: the goal's history, newest first. */
    @Operation(summary = "List a goal's contributions", description = "Newest first. Withdrawals are negative.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "One page of contributions"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid access token",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Goal or workspace not found",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/{goalId}/contributions")
    PageResponse<SavingsContributionDTO> getContributions(@PathVariable UUID workspaceId, @PathVariable UUID goalId,
            @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return savingsGoalService.getContributions(workspaceId, goalId, pageable);
    }

    /** POST /api/v1/workspaces/{id}/savings-goals/{goalId}/contributions: adds or withdraws money. Any member. */
    @Operation(summary = "Add to a savings goal",
            description = "A positive amount saves and a negative one withdraws, never below nothing saved. Members "
                    + "are told when the target is first reached. Returns the goal afterwards.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Contribution added; the goal afterwards",
                    content = @Content(schema = @Schema(implementation = SavingsGoalDTO.class))),
            @ApiResponse(responseCode = "400", description = "Zero, or withdrawing more than is saved",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid access token",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Goal or workspace not found",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/{goalId}/contributions")
    @ResponseStatus(HttpStatus.CREATED)
    SavingsGoalDTO contribute(@PathVariable UUID workspaceId, @PathVariable UUID goalId,
            @Valid @RequestBody AddContributionRequest request) {
        return savingsGoalService.contribute(workspaceId, goalId, request);
    }
}
