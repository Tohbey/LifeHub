package com.lifehub.finance.service;

import java.time.YearMonth;
import java.util.UUID;

import com.lifehub.finance.model.dto.CategoryReportDTO;
import com.lifehub.finance.model.dto.MemberReportDTO;
import com.lifehub.finance.model.dto.MonthlyTrendDTO;

/**
 * Reports over whole months in the workspace's timezone. Ranges are inclusive and at most
 * {@link FinanceReportServiceImpl#MAX_MONTHS} months; a null bound takes a default.
 */
public interface FinanceReportService {

    /** Income, expense and net per month. Defaults to the last twelve months, this one included. */
    MonthlyTrendDTO getMonthlyTrend(UUID workspaceId, YearMonth from, YearMonth to);

    /** Expenses per category against the same number of months before. Defaults to this month. */
    CategoryReportDTO getCategoryReport(UUID workspaceId, YearMonth from, YearMonth to);

    /** Who paid what and who owes whom. Defaults to this month. */
    MemberReportDTO getMemberReport(UUID workspaceId, YearMonth from, YearMonth to);
}
