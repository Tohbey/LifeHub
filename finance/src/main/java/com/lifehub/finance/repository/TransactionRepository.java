package com.lifehub.finance.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import com.lifehub.finance.model.entity.EntryType;
import com.lifehub.finance.model.entity.Transaction;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

    /** Finds a transaction only if it belongs to this workspace and is not deleted. */
    Optional<Transaction> findByIdAndWorkspaceIdAndDeletedAtIsNull(UUID id, UUID workspaceId);

    @Query("""
            select t from Transaction t
            where t.workspaceId = :workspaceId and t.deletedAt is null
              and (:type is null or t.type = :type)
              and (:categoryId is null or t.categoryId = :categoryId)
              and (:from is null or t.occurredAt >= :from)
              and (:to is null or t.occurredAt < :to)
            """)
    /** Pages through a workspace's transactions, with optional filters (null means no filter). */
    Page<Transaction> search(UUID workspaceId, EntryType type, UUID categoryId, Instant from, Instant to,
            Pageable pageable);

    @Query("""
            select new com.lifehub.finance.repository.TransactionTotal(t.currency, t.type, t.categoryId, sum(t.amount))
            from Transaction t
            where t.workspaceId = :workspaceId and t.deletedAt is null and t.occurredAt >= :from and t.occurredAt < :to
            group by t.currency, t.type, t.categoryId
            """)
    /** Totals per currency, type and category between two instants. */
    List<TransactionTotal> totals(UUID workspaceId, Instant from, Instant to);

    @Query("""
            select coalesce(sum(t.amount), 0) from Transaction t
            where t.workspaceId = :workspaceId and t.deletedAt is null
              and t.type = com.lifehub.finance.model.entity.EntryType.EXPENSE
              and t.categoryId = :categoryId and t.currency = :currency
              and t.occurredAt >= :from and t.occurredAt < :to
            """)
    /** What was spent in one category and currency between two instants. */
    BigDecimal spent(UUID workspaceId, UUID categoryId, String currency, Instant from, Instant to);

    @Query("""
            select new com.lifehub.finance.repository.MemberTotal(t.payerUserId, t.currency, t.type, sum(t.amount))
            from Transaction t
            where t.workspaceId = :workspaceId and t.deletedAt is null and t.occurredAt >= :from and t.occurredAt < :to
            group by t.payerUserId, t.currency, t.type
            """)
    /** What each member paid (expenses) or received (income) between two instants, per currency. */
    List<MemberTotal> paidByMember(UUID workspaceId, Instant from, Instant to);

    @Query("""
            select new com.lifehub.finance.repository.MemberTotal(s.userId, t.currency, t.type, sum(s.amount))
            from TransactionSplit s join Transaction t on t.id = s.transactionId
            where t.workspaceId = :workspaceId and t.deletedAt is null and t.occurredAt >= :from and t.occurredAt < :to
              and t.type = com.lifehub.finance.model.entity.EntryType.EXPENSE
            group by s.userId, t.currency, t.type
            """)
    /** Each member's shares of shared expenses between two instants, per currency. */
    List<MemberTotal> sharesByMember(UUID workspaceId, Instant from, Instant to);

    @Query("""
            select new com.lifehub.finance.repository.MemberTotal(t.payerUserId, t.currency, t.type, sum(t.amount))
            from Transaction t
            where t.workspaceId = :workspaceId and t.deletedAt is null and t.occurredAt >= :from and t.occurredAt < :to
              and t.type = com.lifehub.finance.model.entity.EntryType.EXPENSE
              and not exists (select 1 from TransactionSplit s where s.transactionId = t.id)
            group by t.payerUserId, t.currency, t.type
            """)
    /** Expenses without splits between two instants, per payer and currency: the payer's own spending. */
    List<MemberTotal> unsharedByPayer(UUID workspaceId, Instant from, Instant to);

    /** True if this occurrence of a recurring rule was already recorded (deleted transactions included). */
    boolean existsByRecurringTransactionIdAndRecurringOccurrenceOn(UUID recurringTransactionId, LocalDate occurrenceOn);

    /** True if any transaction, deleted ones included, uses the category. */
    boolean existsByCategoryId(UUID categoryId);

    @Query("""
            select t from Transaction t
            where t.workspaceId = :workspaceId and t.deletedAt is null and t.occurredAt >= :from and t.occurredAt < :to
            order by t.occurredAt, t.id
            """)
    /** The live transactions in [from, to), oldest first, for an export. */
    List<Transaction> findForExport(UUID workspaceId, Instant from, Instant to, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("""
            select t from Transaction t
            where t.workspaceId = :workspaceId and t.deletedAt is null
              and t.type = com.lifehub.finance.model.entity.EntryType.EXPENSE
              and t.categoryId = :categoryId and t.currency = :currency
              and t.occurredAt >= :from and t.occurredAt < :to
            """)
    /**
     * The expenses counted against a budget in [from, to), read with a shared lock: a locking read sees expenses
     * other requests have just committed, so two expenses saved at once cannot both miss a threshold.
     */
    List<Transaction> lockBudgetExpenses(UUID workspaceId, UUID categoryId, String currency, Instant from, Instant to);
}
