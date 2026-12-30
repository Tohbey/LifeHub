package com.lifehub.finance.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.lifehub.finance.model.dto.CategoryReportDTO;
import com.lifehub.finance.model.dto.MemberReportDTO;
import com.lifehub.finance.model.dto.MonthlyTrendDTO;
import com.lifehub.finance.model.entity.EntryType;
import com.lifehub.finance.repository.MemberTotal;
import com.lifehub.finance.repository.TransactionTotal;

class FinanceReportsTest {

    private final UUID food = UUID.randomUUID();
    private final UUID fun = UUID.randomUUID();

    @Test
    void aTrendHasEveryMonthWithZerosAndAverages() {
        Map<YearMonth, List<TransactionTotal>> byMonth = new LinkedHashMap<>();
        byMonth.put(YearMonth.of(2026, 9), List.of(income("1000.00"), expense(food, "300.00")));
        byMonth.put(YearMonth.of(2026, 10), List.of());
        byMonth.put(YearMonth.of(2026, 11), List.of(income("1000.00"), expense(food, "100.00"), expense(fun, "50.00")));

        MonthlyTrendDTO.CurrencyTrend gbp = FinanceReports.trend(byMonth).get(0);

        assertThat(gbp.months()).extracting(MonthlyTrendDTO.Month::month)
                .containsExactly(YearMonth.of(2026, 9), YearMonth.of(2026, 10), YearMonth.of(2026, 11));
        assertThat(gbp.months().get(1).net()).isEqualByComparingTo("0");
        assertThat(gbp.months().get(2).net()).isEqualByComparingTo("850.00");
        assertThat(gbp.totalExpense()).isEqualByComparingTo("450.00");
        assertThat(gbp.averageExpense()).isEqualByComparingTo("150.00");
        assertThat(gbp.averageIncome()).isEqualByComparingTo("666.67");
    }

    @Test
    void categoriesCompareWithThePeriodBefore() {
        var report = FinanceReports.categories(
                List.of(expense(food, "150.00"), expense(null, "50.00"), income("999.00")),
                List.of(expense(food, "100.00"), expense(fun, "40.00")),
                id -> id.equals(food) ? "Food" : "Fun").get(0);

        assertThat(report.total()).isEqualByComparingTo("200.00");
        assertThat(report.previousTotal()).isEqualByComparingTo("140.00");
        assertThat(report.categories()).extracting(CategoryReportDTO.CategoryRow::name)
                .containsExactly("Food", "Uncategorised", "Fun");
        CategoryReportDTO.CategoryRow foodRow = report.categories().get(0);
        assertThat(foodRow.changePercent()).isEqualTo(50);
        assertThat(foodRow.sharePercent()).isEqualTo(75);
        assertThat(report.categories().get(1).changePercent()).isNull();
        assertThat(report.categories().get(2).changePercent()).isEqualTo(-100);
    }

    @Test
    void memberBalancesShowWhoIsOwed() {
        UUID alex = UUID.randomUUID();
        UUID sam = UUID.randomUUID();
        // Alex paid a 100.00 shared bill split 50/50 and 20.00 of their own; Sam paid nothing but earned 500.00.
        var report = FinanceReports.members(
                List.of(new MemberTotal(alex, "GBP", EntryType.EXPENSE, new BigDecimal("120.00")),
                        new MemberTotal(sam, "GBP", EntryType.INCOME, new BigDecimal("500.00"))),
                List.of(new MemberTotal(alex, "GBP", EntryType.EXPENSE, new BigDecimal("50.00")),
                        new MemberTotal(sam, "GBP", EntryType.EXPENSE, new BigDecimal("50.00"))),
                List.of(new MemberTotal(alex, "GBP", EntryType.EXPENSE, new BigDecimal("20.00")))).get(0);

        assertThat(report.members()).extracting(MemberReportDTO.MemberRow::userId).containsExactly(alex, sam);
        assertThat(report.members().get(0).balance()).isEqualByComparingTo("50.00");
        assertThat(report.members().get(1).balance()).isEqualByComparingTo("-50.00");
        assertThat(report.members().get(1).income()).isEqualByComparingTo("500.00");
    }

    private static TransactionTotal income(String amount) {
        return new TransactionTotal("GBP", EntryType.INCOME, null, new BigDecimal(amount));
    }

    private static TransactionTotal expense(UUID category, String amount) {
        return new TransactionTotal("GBP", EntryType.EXPENSE, category, new BigDecimal(amount));
    }
}
