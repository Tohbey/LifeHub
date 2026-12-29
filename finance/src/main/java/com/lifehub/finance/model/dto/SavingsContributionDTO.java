package com.lifehub.finance.model.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** One contribution; a negative amount is a withdrawal. */
public record SavingsContributionDTO(UUID id, UUID userId, BigDecimal amount, String note, Instant createdAt) {
}
