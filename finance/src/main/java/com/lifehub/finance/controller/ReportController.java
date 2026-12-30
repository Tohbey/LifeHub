package com.lifehub.finance.controller;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.UUID;

import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.lifehub.finance.model.dto.CategoryReportDTO;
import com.lifehub.finance.model.dto.MemberReportDTO;
import com.lifehub.finance.model.dto.MonthlyTrendDTO;
import com.lifehub.finance.service.FinanceReportService;
import com.lifehub.starter.web.ApiException;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/** Months are YYYY-MM in the workspace's timezone; ranges are inclusive and at most 24 months. */
@RestController
@Tag(name = "Finance reports", description = "Trends, category comparisons and who-paid-what over whole months.")
@RequestMapping("/api/v1/workspaces/{workspaceId}/finance/reports")
@RequiredArgsConstructor
class ReportController {

    private final FinanceReportService reportService;

    /** GET /api/v1/workspaces/{id}/finance/reports/monthly: income, expense and net per month. */
    @Operation(summary = "Monthly trend",
            description = "Income, expense and net for each month from 'from' to 'to' (YYYY-MM, inclusive), per "
                    + "currency, with totals and monthly averages. Defaults to the last twelve months.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "The report",
                    content = @Content(schema = @Schema(implementation = MonthlyTrendDTO.class))),
            @ApiResponse(responseCode = "400", description = "A bad month, a backwards range or more than 24 months",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid access token",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Workspace not found, or you are not a member of it",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/monthly")
    MonthlyTrendDTO getMonthlyTrend(@PathVariable UUID workspaceId,
            @Parameter(example = "2026-01") @RequestParam(required = false) String from,
            @Parameter(example = "2026-12") @RequestParam(required = false) String to) {
        return reportService.getMonthlyTrend(workspaceId, month("from", from), month("to", to));
    }

    /** GET /api/v1/workspaces/{id}/finance/reports/categories: expenses per category against the period before. */
    @Operation(summary = "Spending by category",
            description = "Expenses per category for 'from' to 'to' (YYYY-MM, inclusive; this month by default), "
                    + "compared with the same number of months just before, with each category's share.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "The report",
                    content = @Content(schema = @Schema(implementation = CategoryReportDTO.class))),
            @ApiResponse(responseCode = "400", description = "A bad month, a backwards range or more than 24 months",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid access token",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Workspace not found, or you are not a member of it",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/categories")
    CategoryReportDTO getCategoryReport(@PathVariable UUID workspaceId,
            @Parameter(example = "2026-11") @RequestParam(required = false) String from,
            @Parameter(example = "2026-11") @RequestParam(required = false) String to) {
        return reportService.getCategoryReport(workspaceId, month("from", from), month("to", to));
    }

    /** GET /api/v1/workspaces/{id}/finance/reports/members: what each member paid and owes. */
    @Operation(summary = "Spending by member",
            description = "For 'from' to 'to' (YYYY-MM, inclusive; this month by default): what each member paid, "
                    + "their share of expenses and the balance between them, per currency. A positive balance means "
                    + "the others owe them.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "The report",
                    content = @Content(schema = @Schema(implementation = MemberReportDTO.class))),
            @ApiResponse(responseCode = "400", description = "A bad month, a backwards range or more than 24 months",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid access token",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Workspace not found, or you are not a member of it",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/members")
    MemberReportDTO getMemberReport(@PathVariable UUID workspaceId,
            @Parameter(example = "2026-11") @RequestParam(required = false) String from,
            @Parameter(example = "2026-11") @RequestParam(required = false) String to) {
        return reportService.getMemberReport(workspaceId, month("from", from), month("to", to));
    }

    /** Parses YYYY-MM, or null when absent. */
    private static YearMonth month(String name, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return YearMonth.parse(value.strip());
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest("'" + name + "' must be a month such as 2026-11.");
        }
    }
}
