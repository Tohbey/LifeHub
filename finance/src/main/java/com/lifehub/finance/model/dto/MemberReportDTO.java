package com.lifehub.finance.model.dto;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

/**
 * Who paid and who spent, per currency, for a range of months. A member's share is their split of shared
 * expenses plus the expenses they paid that were not split. A positive balance means the household owes them.
 */
public record MemberReportDTO(YearMonth from, YearMonth to, List<CurrencyMembers> currencies) {

    public record CurrencyMembers(String currency, List<MemberRow> members) {
    }

    /**
     * @param paid    expenses this member paid
     * @param share   this member's share of expenses
     * @param balance paid minus share
     * @param income  income this member received
     */
    public record MemberRow(UUID userId, BigDecimal paid, BigDecimal share, BigDecimal balance, BigDecimal income) {
    }
}
