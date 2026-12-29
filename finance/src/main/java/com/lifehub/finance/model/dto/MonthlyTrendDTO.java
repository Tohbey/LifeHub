package com.lifehub.finance.model.dto;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/** Income, expense and net per month (in the workspace's timezone), per currency. Months with nothing show zero. */
public record MonthlyTrendDTO(YearMonth from, YearMonth to, List<CurrencyTrend> currencies) {

    /** @param averageIncome and {@code averageExpense} are over every month in the range, rounded to the penny */
    public record CurrencyTrend(String currency, BigDecimal totalIncome, BigDecimal totalExpense,
            BigDecimal averageIncome, BigDecimal averageExpense, List<Month> months) {
    }

    public record Month(YearMonth month, BigDecimal income, BigDecimal expense, BigDecimal net) {
    }
}
