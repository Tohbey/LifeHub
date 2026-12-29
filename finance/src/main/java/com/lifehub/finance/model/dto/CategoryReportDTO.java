package com.lifehub.finance.model.dto;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

/**
 * Expenses per category for a range of months, compared with the same number of months just before it.
 *
 * @param previousFrom first month of the comparison period
 * @param previousTo   last month of the comparison period
 */
public record CategoryReportDTO(YearMonth from, YearMonth to, YearMonth previousFrom, YearMonth previousTo,
        List<CurrencyCategories> currencies) {

    public record CurrencyCategories(String currency, BigDecimal total, BigDecimal previousTotal,
            List<CategoryRow> categories) {
    }

    /**
     * @param categoryId    null for uncategorised expenses
     * @param change        amount minus previousAmount
     * @param changePercent the change as a whole percentage of previousAmount, or null when there was none before
     * @param sharePercent  this category's share of the period's total, as a whole percentage
     */
    public record CategoryRow(UUID categoryId, String name, BigDecimal amount, BigDecimal previousAmount,
            BigDecimal change, Integer changePercent, int sharePercent) {
    }
}
