package com.lifehub.finance.service;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.lifehub.finance.model.dto.CategoryReportDTO;
import com.lifehub.finance.model.dto.MemberReportDTO;
import com.lifehub.finance.model.dto.MonthlyTrendDTO;
import com.lifehub.finance.model.entity.Category;
import com.lifehub.finance.repository.CategoryRepository;
import com.lifehub.finance.repository.TransactionRepository;
import com.lifehub.finance.repository.TransactionTotal;
import com.lifehub.starter.membership.WorkspaceAccess;
import com.lifehub.starter.membership.WorkspaceTimezones;
import com.lifehub.starter.web.ApiException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
class FinanceReportServiceImpl implements FinanceReportService {

    /** The longest range a report covers. */
    static final int MAX_MONTHS = 24;

    private final WorkspaceAccess access;
    private final TransactionRepository transactions;
    private final CategoryRepository categories;
    private final WorkspaceTimezones zones;
    private final Clock clock;

    /** Checks membership, then sums each month on its own (at most 24 small grouped queries). */
    @Override
    @Transactional(readOnly = true)
    public MonthlyTrendDTO getMonthlyTrend(UUID workspaceId, YearMonth from, YearMonth to) {
        access.require(workspaceId);
        ZoneId zone = zones.zoneOf(workspaceId);
        YearMonth end = to != null ? to : thisMonth(zone);
        YearMonth start = from != null ? from : end.minusMonths(11);
        requireRange(start, end);
        Map<YearMonth, List<TransactionTotal>> byMonth = new LinkedHashMap<>();
        for (YearMonth m = start; !m.isAfter(end); m = m.plusMonths(1)) {
            byMonth.put(m, transactions.totals(workspaceId, BudgetThresholds.start(m, zone), BudgetThresholds.end(m, zone)));
        }
        return new MonthlyTrendDTO(start, end, FinanceReports.trend(byMonth));
    }

    /** Checks membership, then compares the range with the same number of months just before it. */
    @Override
    @Transactional(readOnly = true)
    public CategoryReportDTO getCategoryReport(UUID workspaceId, YearMonth from, YearMonth to) {
        access.require(workspaceId);
        ZoneId zone = zones.zoneOf(workspaceId);
        YearMonth end = to != null ? to : from != null ? from : thisMonth(zone);
        YearMonth start = from != null ? from : end;
        requireRange(start, end);
        long length = ChronoUnit.MONTHS.between(start, end) + 1;
        YearMonth previousEnd = start.minusMonths(1);
        YearMonth previousStart = start.minusMonths(length);
        List<TransactionTotal> current = transactions.totals(workspaceId, BudgetThresholds.start(start, zone),
                BudgetThresholds.end(end, zone));
        List<TransactionTotal> previous = transactions.totals(workspaceId, BudgetThresholds.start(previousStart, zone),
                BudgetThresholds.end(previousEnd, zone));
        Map<UUID, String> names = categories.findAllById(Stream.concat(current.stream(), previous.stream())
                        .map(TransactionTotal::categoryId).filter(Objects::nonNull).distinct().toList()).stream()
                .collect(Collectors.toMap(Category::getId, Category::getName));
        return new CategoryReportDTO(start, end, previousStart, previousEnd,
                FinanceReports.categories(current, previous, id -> names.getOrDefault(id, "Unknown")));
    }

    /** Checks membership, then combines what each member paid with their shares. */
    @Override
    @Transactional(readOnly = true)
    public MemberReportDTO getMemberReport(UUID workspaceId, YearMonth from, YearMonth to) {
        access.require(workspaceId);
        ZoneId zone = zones.zoneOf(workspaceId);
        YearMonth end = to != null ? to : from != null ? from : thisMonth(zone);
        YearMonth start = from != null ? from : end;
        requireRange(start, end);
        Instant a = BudgetThresholds.start(start, zone);
        Instant b = BudgetThresholds.end(end, zone);
        return new MemberReportDTO(start, end, FinanceReports.members(transactions.paidByMember(workspaceId, a, b),
                transactions.sharesByMember(workspaceId, a, b), transactions.unsharedByPayer(workspaceId, a, b)));
    }

    private YearMonth thisMonth(ZoneId zone) {
        return YearMonth.from(clock.instant().atZone(zone));
    }

    /** The range must run forwards and cover at most {@link #MAX_MONTHS} months. */
    private static void requireRange(YearMonth from, YearMonth to) {
        if (from.isAfter(to)) {
            throw ApiException.badRequest("'from' must not be after 'to'.");
        }
        if (ChronoUnit.MONTHS.between(from, to) + 1 > MAX_MONTHS) {
            throw ApiException.badRequest("A report covers at most " + MAX_MONTHS + " months.");
        }
    }
}
