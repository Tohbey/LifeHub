package com.lifehub.finance.controller;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.data.domain.Pageable;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.lifehub.finance.model.dto.CreateRecurringTransactionRequest;
import com.lifehub.finance.model.dto.RecurringTransactionDTO;
import com.lifehub.finance.model.dto.SubscriptionSummaryDTO;
import com.lifehub.finance.model.dto.UpdateRecurringTransactionRequest;
import com.lifehub.finance.service.RecurringTransactionService;
import com.lifehub.starter.web.PageResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@Tag(name = "Recurring transactions",
        description = "Income and expenses recorded on a schedule, and subscription tracking.")
@RequestMapping("/api/v1/workspaces/{workspaceId}/finance")
@RequiredArgsConstructor
class RecurringTransactionController {

    private final RecurringTransactionService recurringService;

    /** GET /api/v1/workspaces/{id}/finance/recurring-transactions: the rules, optionally only subscriptions. */
    @Operation(summary = "List recurring transactions",
            description = "Each rule with its next occurrence and average monthly cost. subscription=true lists only "
                    + "subscriptions, false only the others.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "One page of rules"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid access token",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Workspace not found, or you are not a member of it",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "503",
                    description = "Membership could not be checked right now; try again shortly",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/recurring-transactions")
    PageResponse<RecurringTransactionDTO> getRules(@PathVariable UUID workspaceId,
            @RequestParam(required = false) Boolean subscription,
            @PageableDefault(sort = "nextRunOn") Pageable pageable) {
        return recurringService.getRules(workspaceId, subscription, pageable);
    }

    /** GET /api/v1/workspaces/{id}/finance/recurring-transactions/{ruleId}: one rule. */
    @Operation(summary = "Get a recurring transaction")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "The rule",
                    content = @Content(schema = @Schema(implementation = RecurringTransactionDTO.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid access token",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Rule or workspace not found",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/recurring-transactions/{ruleId}")
    RecurringTransactionDTO getRule(@PathVariable UUID workspaceId, @PathVariable UUID ruleId) {
        return recurringService.getRule(workspaceId, ruleId);
    }

    /** POST /api/v1/workspaces/{id}/finance/recurring-transactions: sets up a recurring transaction. Any member. */
    @Operation(summary = "Set up a recurring transaction",
            description = "Records the amount on a schedule, from the first occurrence on or after today; earlier "
                    + "occurrences are not back-filled. Mark an expense as a subscription to track it and, optionally, "
                    + "remind members before it renews.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Rule created",
                    content = @Content(schema = @Schema(implementation = RecurringTransactionDTO.class))),
            @ApiResponse(responseCode = "400",
                    description = "Invalid request, a category of the wrong type, a payer who is not a member, or a "
                            + "schedule with no occurrences left",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid access token",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Workspace not found, or you are not a member of it",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/recurring-transactions")
    @ResponseStatus(HttpStatus.CREATED)
    RecurringTransactionDTO createRule(@PathVariable UUID workspaceId,
            @Valid @RequestBody CreateRecurringTransactionRequest request) {
        return recurringService.createRule(workspaceId, request);
    }

    /** PATCH /api/v1/workspaces/{id}/finance/recurring-transactions/{ruleId}: changes, pauses or resumes a rule. */
    @Operation(summary = "Change a recurring transaction",
            description = "Applies to occurrences from now on. paused=true stops recording until resumed; occurrences "
                    + "while paused are skipped. The creator, the payer, an owner or an admin only.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Rule changed",
                    content = @Content(schema = @Schema(implementation = RecurringTransactionDTO.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request data",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid access token",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Not allowed to change this rule",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Rule or workspace not found",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PatchMapping("/recurring-transactions/{ruleId}")
    RecurringTransactionDTO updateRule(@PathVariable UUID workspaceId, @PathVariable UUID ruleId,
            @Valid @RequestBody UpdateRecurringTransactionRequest request) {
        return recurringService.updateRule(workspaceId, ruleId, request);
    }

    /** DELETE /api/v1/workspaces/{id}/finance/recurring-transactions/{ruleId}: stops and deletes a rule. */
    @Operation(summary = "Delete a recurring transaction",
            description = "Nothing more is recorded. Transactions already recorded stay.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "204", description = "Rule deleted", content = @Content),
            @ApiResponse(responseCode = "401", description = "Missing or invalid access token",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Not allowed to delete this rule",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Rule or workspace not found",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @DeleteMapping("/recurring-transactions/{ruleId}")
    ResponseEntity<Void> deleteRule(@PathVariable UUID workspaceId, @PathVariable UUID ruleId) {
        recurringService.deleteRule(workspaceId, ruleId);
        return ResponseEntity.noContent().build();
    }

    /** GET /api/v1/workspaces/{id}/finance/subscriptions/summary: subscription costs and upcoming renewals. */
    @Operation(summary = "Summarise subscriptions",
            description = "Monthly and yearly cost of active subscriptions per currency, and those renewing within "
                    + "the next 'days' days (30 by default).")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "The summary",
                    content = @Content(schema = @Schema(implementation = SubscriptionSummaryDTO.class))),
            @ApiResponse(responseCode = "400", description = "'days' is not between 1 and 366",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid access token",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Workspace not found, or you are not a member of it",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/subscriptions/summary")
    SubscriptionSummaryDTO getSubscriptionSummary(@PathVariable UUID workspaceId,
            @RequestParam(defaultValue = "30") int days) {
        return recurringService.getSubscriptionSummary(workspaceId, days);
    }
}
