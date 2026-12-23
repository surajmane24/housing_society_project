package com.hsp.expense.service;

import com.hsp.common.time.BusinessTime;
import com.hsp.expense.dto.ExpenseActions;
import com.hsp.expense.dto.ExpenseDetails;
import com.hsp.expense.dto.ExpenseFileView;
import com.hsp.expense.dto.ExpenseWaitingFor;
import com.hsp.expense.entity.Expense;
import com.hsp.expense.entity.ExpenseStatus;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.people.service.ResidentAccessService.MemberSummary;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** Turns an expense into what the committee sees, with the names of the persons and what the caller may do. In the caller's transaction. */
@Component
class ExpenseViews {

    private static final String UNKNOWN = "Unknown";

    private final ExpenseFiles files;
    private final ResidentAccessService access;
    private final Clock clock;

    ExpenseViews(ExpenseFiles files, ResidentAccessService access, Clock clock) {
        this.files = files;
        this.access = access;
        this.clock = clock;
    }

    ExpenseDetails details(Expense e, UUID callerId) {
        Set<UUID> people = Stream.of(e.getEnteredByMemberId(), e.getChangedByMemberId(), e.getSenderMemberId(), e.getApprovedByMemberId(), e.getRejectedByMemberId(),
                e.getCancelledByMemberId()).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, MemberSummary> names = access.summaries(people, false);
        List<ExpenseFileView> bills = files.of(e).stream().map(ExpenseFileView::of).toList();
        boolean senderOnly = e.getStatus() == ExpenseStatus.WAITING_APPROVAL || e.getStatus() == ExpenseStatus.REJECTED;
        return new ExpenseDetails(e.getId(), e.getVersion(), e.getStatus(), e.getStatus().isCounted(), e.getExpenseDate(), e.getCategory(), e.getVendor(), e.getAmount(), e.getDescription(),
                e.getBillNumber(), e.getPaymentMode(), e.getPaymentReference(), bills,
                name(names, e.getEnteredByMemberId()), e.getEnteredAt(),
                name(names, e.getChangedByMemberId()), e.getChangedAt(),
                name(names, e.getSenderMemberId()), e.getSentAt(),
                name(names, e.getApprovedByMemberId()), e.getApprovedAt(),
                name(names, e.getRejectedByMemberId()), e.getRejectedAt(), e.getRejectReason(),
                name(names, e.getCancelledByMemberId()), e.getCancelledAt(), e.getCancelReason(),
                allowed(e, callerId), e.getStatus() == ExpenseStatus.WAITING_APPROVAL && e.isSender(callerId) ? ExpenseWaitingFor.OTHERS : null, senderOnly ? name(names, e.getSenderMemberId()) : null);
    }

    String nameOf(UUID memberId) {
        return name(access.summaries(Set.of(memberId), false), memberId);
    }

    private ExpenseActions allowed(Expense e, UUID callerId) {
        boolean change = ExpenseStatusPolicy.mayChange(e.getStatus(), e.isSender(callerId)).isEmpty() && !ExpenseRules.isTooOld(e.getExpenseDate(), BusinessTime.today(clock));
        return new ExpenseActions(change, ExpenseStatusPolicy.mayCancel(e.getStatus()).isEmpty(),
                ExpenseStatusPolicy.mayDecide(e.getStatus(), e.isSender(callerId)).isEmpty());
    }

    private static String name(Map<UUID, MemberSummary> names, UUID memberId) {
        if (memberId == null) {
            return null;
        }
        MemberSummary s = names.get(memberId);
        return s == null ? UNKNOWN : s.name();
    }
}
