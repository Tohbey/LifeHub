package com.lifehub.finance.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.stereotype.Repository;

import com.lifehub.finance.model.entity.RecurringTransaction;

@Repository
public interface RecurringTransactionRepository extends JpaRepository<RecurringTransaction, UUID> {

    @Query("""
            select r from RecurringTransaction r
            where r.workspaceId = :workspaceId and (:subscription is null or r.subscription = :subscription)
            """)
    /** Pages through a workspace's rules, optionally only subscriptions (true) or only the others (false). */
    Page<RecurringTransaction> search(UUID workspaceId, Boolean subscription, Pageable pageable);

    /** Every subscription of a workspace, for the subscription summary. */
    List<RecurringTransaction> findByWorkspaceIdAndSubscriptionTrue(UUID workspaceId);

    /** Finds a rule only if it belongs to this workspace. */
    Optional<RecurringTransaction> findByIdAndWorkspaceId(UUID id, UUID workspaceId);

    /** True if any rule uses the category. */
    boolean existsByCategoryId(UUID categoryId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    // -2 is Hibernate's SKIP LOCKED: a second finance instance takes other rows instead of waiting.
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("""
            select r from RecurringTransaction r
            where r.paused = false and r.nextRunAt <= :now
            order by r.nextRunAt
            limit 50
            """)
    /** Active rules with an occurrence due, locked for this transaction. */
    List<RecurringTransaction> lockDue(Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("""
            select r from RecurringTransaction r
            where r.paused = false and r.remindAt <= :now
            order by r.remindAt
            limit 50
            """)
    /** Active rules whose reminder is due, locked for this transaction. */
    List<RecurringTransaction> lockDueReminders(Instant now);
}
