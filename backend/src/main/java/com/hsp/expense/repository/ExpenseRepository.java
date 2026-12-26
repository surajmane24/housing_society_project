package com.hsp.expense.repository;

import com.hsp.common.entity.HspRepository;
import com.hsp.expense.entity.Expense;
import com.hsp.expense.entity.ExpenseCategory;
import com.hsp.expense.entity.ExpenseStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/**
 * The expenses of the society of the request. Every sum is made by the database from the stored amounts (AC-7.5). The caller passes which
 * statuses count ({@link ExpenseStatus#COUNTED}), so the rule stays in one place.
 */
@Transactional(readOnly = true)
public interface ExpenseRepository extends HspRepository<Expense, UUID> {

    /**
     * The filter of the list, written once for the page, its count and the sum above it (AC-3.2). Every parameter is always given: no filter is
     * the whole range, all categories, all statuses and {@code %}. The vendor is never empty, so {@code %} finds every expense.
     */
    String FILTER = " e.expenseDate between :from and :to and e.category in :categories and e.status in :statuses and (lower(e.vendor) like :search escape '\\'"
            + " or lower(e.description) like :search escape '\\' or lower(e.billNumber) like :search escape '\\')";

    record CategorySum(ExpenseCategory category, long count, BigDecimal amount) {}

    record MonthSum(int year, int month, BigDecimal amount) {}

    /** {@code amount} is null when there is no expense. */
    record Sum(long count, BigDecimal amount) {}

    Optional<Expense> findByRequestKey(UUID requestKey);

    @Query(value = "select e from Expense e where" + FILTER, countQuery = "select count(e) from Expense e where" + FILTER)
    Page<Expense> find(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("categories") Collection<ExpenseCategory> categories,
            @Param("statuses") Collection<ExpenseStatus> statuses, @Param("search") String search, Pageable page);

    /** One page without its count: a step of the file (F-012 E10). */
    @Query("select e from Expense e where" + FILTER)
    List<Expense> findStep(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("categories") Collection<ExpenseCategory> categories,
            @Param("statuses") Collection<ExpenseStatus> statuses, @Param("search") String search, Pageable page);

    @Query("select count(e) from Expense e where" + FILTER)
    long countOf(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("categories") Collection<ExpenseCategory> categories,
            @Param("statuses") Collection<ExpenseStatus> statuses, @Param("search") String search);

    @Query("select coalesce(sum(e.amount), 0) from Expense e where" + FILTER + " and e.status in :counted")
    BigDecimal sumOf(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("categories") Collection<ExpenseCategory> categories,
            @Param("statuses") Collection<ExpenseStatus> statuses, @Param("search") String search, @Param("counted") Collection<ExpenseStatus> counted);

    @Query("""
            select new com.hsp.expense.repository.ExpenseRepository$CategorySum(e.category, count(e), sum(e.amount)) from Expense e
            where e.expenseDate between :from and :to and e.status in :statuses group by e.category""")
    List<CategorySum> sumByCategory(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("statuses") Collection<ExpenseStatus> statuses);

    @Query("""
            select new com.hsp.expense.repository.ExpenseRepository$MonthSum(year(e.expenseDate), month(e.expenseDate), sum(e.amount)) from Expense e
            where e.expenseDate between :from and :to and e.status in :statuses group by year(e.expenseDate), month(e.expenseDate)""")
    List<MonthSum> sumByMonth(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("statuses") Collection<ExpenseStatus> statuses);

    @Query("""
            select new com.hsp.expense.repository.ExpenseRepository$Sum(count(e), sum(e.amount)) from Expense e
            where e.expenseDate between :from and :to and e.status = :status""")
    Sum sumOfStatus(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("status") ExpenseStatus status);

    /** AC-6.8: waiting expenses that somebody else sent. */
    @Query("select count(e) from Expense e where e.status = com.hsp.expense.entity.ExpenseStatus.WAITING_APPROVAL and e.senderMemberId <> :member")
    long countWaitingOfOthers(@Param("member") UUID member);
}
