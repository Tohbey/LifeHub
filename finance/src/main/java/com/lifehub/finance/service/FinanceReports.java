package com.lifehub.finance.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;

import com.lifehub.finance.model.dto.CategoryReportDTO;
import com.lifehub.finance.model.dto.MemberReportDTO;
import com.lifehub.finance.model.dto.MonthlyTrendDTO;
import com.lifehub.finance.model.entity.EntryType;
import com.lifehub.finance.repository.MemberTotal;
import com.lifehub.finance.repository.TransactionTotal;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** Builds the reports from query rows. Pure, so the arithmetic is tested without a database. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class FinanceReports {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    /** One row per month and currency; every month in the map appears, with zeros where nothing happened. */
    public static List<MonthlyTrendDTO.CurrencyTrend> trend(Map<YearMonth, List<TransactionTotal>> byMonth) {
        Set<String> currencies = new TreeSet<>();
        byMonth.values().forEach(rows -> rows.forEach(r -> currencies.add(r.currency())));
        List<MonthlyTrendDTO.CurrencyTrend> result = new ArrayList<>();
        for (String currency : currencies) {
            List<MonthlyTrendDTO.Month> months = new ArrayList<>();
            BigDecimal totalIncome = ZERO;
            BigDecimal totalExpense = ZERO;
            for (var entry : new TreeMap<>(byMonth).entrySet()) {
                BigDecimal income = sum(entry.getValue(), currency, EntryType.INCOME);
                BigDecimal expense = sum(entry.getValue(), currency, EntryType.EXPENSE);
                months.add(new MonthlyTrendDTO.Month(entry.getKey(), income, expense, income.subtract(expense)));
                totalIncome = totalIncome.add(income);
                totalExpense = totalExpense.add(expense);
            }
            BigDecimal count = BigDecimal.valueOf(Math.max(1, months.size()));
            result.add(new MonthlyTrendDTO.CurrencyTrend(currency, totalIncome, totalExpense,
                    totalIncome.divide(count, 2, RoundingMode.HALF_UP), totalExpense.divide(count, 2, RoundingMode.HALF_UP),
                    months));
        }
        return result;
    }

    /** Expenses per category now and before, per currency, largest first. */
    public static List<CategoryReportDTO.CurrencyCategories> categories(List<TransactionTotal> current,
            List<TransactionTotal> previous, Function<UUID, String> names) {
        Set<String> currencies = new TreeSet<>();
        current.stream().filter(FinanceReports::isExpense).forEach(r -> currencies.add(r.currency()));
        previous.stream().filter(FinanceReports::isExpense).forEach(r -> currencies.add(r.currency()));
        List<CategoryReportDTO.CurrencyCategories> result = new ArrayList<>();
        for (String currency : currencies) {
            Map<UUID, BigDecimal> now = byCategory(current, currency);
            Map<UUID, BigDecimal> before = byCategory(previous, currency);
            BigDecimal total = now.values().stream().reduce(ZERO, BigDecimal::add);
            BigDecimal previousTotal = before.values().stream().reduce(ZERO, BigDecimal::add);
            Set<UUID> ids = new HashSet<>(now.keySet());
            ids.addAll(before.keySet());
            List<CategoryReportDTO.CategoryRow> rows = ids.stream()
                    .map(id -> {
                        BigDecimal amount = now.getOrDefault(id, ZERO);
                        BigDecimal was = before.getOrDefault(id, ZERO);
                        return new CategoryReportDTO.CategoryRow(id, id == null ? "Uncategorised" : names.apply(id),
                                amount, was, amount.subtract(was), percentChange(was, amount), share(amount, total));
                    })
                    .sorted(Comparator.comparing(CategoryReportDTO.CategoryRow::amount).reversed()
                            .thenComparing(CategoryReportDTO.CategoryRow::name))
                    .toList();
            result.add(new CategoryReportDTO.CurrencyCategories(currency, total, previousTotal, rows));
        }
        return result;
    }

    /** Paid, share, balance and income per member and currency, biggest balance first. */
    public static List<MemberReportDTO.CurrencyMembers> members(List<MemberTotal> paid, List<MemberTotal> shares,
            List<MemberTotal> unshared) {
        Map<String, Map<UUID, BigDecimal[]>> byCurrency = new TreeMap<>();
        // [0] paid, [1] share, [2] income
        paid.forEach(r -> slot(byCurrency, r)[r.type() == EntryType.INCOME ? 2 : 0] =
                slot(byCurrency, r)[r.type() == EntryType.INCOME ? 2 : 0].add(r.amount()));
        shares.forEach(r -> slot(byCurrency, r)[1] = slot(byCurrency, r)[1].add(r.amount()));
        unshared.forEach(r -> slot(byCurrency, r)[1] = slot(byCurrency, r)[1].add(r.amount()));
        List<MemberReportDTO.CurrencyMembers> result = new ArrayList<>();
        byCurrency.forEach((currency, members) -> result.add(new MemberReportDTO.CurrencyMembers(currency,
                members.entrySet().stream()
                        .map(e -> new MemberReportDTO.MemberRow(e.getKey(), e.getValue()[0], e.getValue()[1],
                                e.getValue()[0].subtract(e.getValue()[1]), e.getValue()[2]))
                        .sorted(Comparator.comparing(MemberReportDTO.MemberRow::balance).reversed()
                                .thenComparing(MemberReportDTO.MemberRow::userId))
                        .toList())));
        return result;
    }

    /** The change as a whole percentage of the earlier amount, or null when there was nothing before. */
    static Integer percentChange(BigDecimal before, BigDecimal after) {
        if (before.signum() == 0) {
            return null;
        }
        return after.subtract(before).multiply(HUNDRED).divide(before, 0, RoundingMode.HALF_UP).intValue();
    }

    /** A part of a total as a whole percentage. */
    static int share(BigDecimal part, BigDecimal total) {
        return total.signum() == 0 ? 0 : part.multiply(HUNDRED).divide(total, 0, RoundingMode.HALF_UP).intValue();
    }

    private static BigDecimal[] slot(Map<String, Map<UUID, BigDecimal[]>> byCurrency, MemberTotal r) {
        return byCurrency.computeIfAbsent(r.currency(), c -> new HashMap<>())
                .computeIfAbsent(r.userId(), u -> new BigDecimal[] { ZERO, ZERO, ZERO });
    }

    private static boolean isExpense(TransactionTotal r) {
        return r.type() == EntryType.EXPENSE;
    }

    private static Map<UUID, BigDecimal> byCategory(List<TransactionTotal> rows, String currency) {
        Map<UUID, BigDecimal> result = new HashMap<>();
        rows.stream().filter(r -> isExpense(r) && r.currency().equals(currency))
                .forEach(r -> result.merge(r.categoryId(), r.amount(), BigDecimal::add));
        return result;
    }

    private static BigDecimal sum(List<TransactionTotal> rows, String currency, EntryType type) {
        return rows.stream().filter(r -> r.type() == type && r.currency().equals(currency))
                .map(TransactionTotal::amount).reduce(ZERO, BigDecimal::add);
    }
}
