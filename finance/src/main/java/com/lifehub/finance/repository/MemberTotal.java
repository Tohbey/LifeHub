package com.lifehub.finance.repository;

import java.math.BigDecimal;
import java.util.UUID;

import com.lifehub.finance.model.entity.EntryType;

/**
 * One row of a member report: a member's total of one currency and type. A top-level record, because Hibernate's
 * {@code select new} cannot name a record nested in another type.
 */
public record MemberTotal(UUID userId, String currency, EntryType type, BigDecimal amount) {
}
