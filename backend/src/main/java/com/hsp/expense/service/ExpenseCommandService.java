package com.hsp.expense.service;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.storage.AttachResult;
import com.hsp.common.text.ReasonRules;
import com.hsp.common.time.BusinessTime;
import com.hsp.common.web.RequestKeys;
import com.hsp.expense.dto.ExpenseChange;
import com.hsp.expense.dto.ExpenseDetails;
import com.hsp.expense.dto.ExpenseForm;
import com.hsp.expense.entity.Expense;
import com.hsp.expense.entity.ExpenseStatus;
import com.hsp.expense.repository.ExpenseRepository;
import com.hsp.expense.service.ExpenseAudit.Before;
import com.hsp.expense.service.ExpenseStatusPolicy.AfterSave;
import com.hsp.people.service.CallerCheck;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every write of an expense (F-007 design 5.3): one transaction whose FIRST statement is {@link ExpenseLock}, so nothing is read before it.
 * Then always in this order: is the caller still allowed, the expense, its status, its Sender, the version the person saw, the form, the
 * files, the save, the audit row, the message. All or nothing (AC-1.8): the storage itself is never called here.
 */
@Service
public class ExpenseCommandService {

    /** The expense, and whether this call entered it (201) or the same form had been saved before (200). */
    public record Entered(ExpenseDetails expense, boolean created) {}

    private final ExpenseLock lock;
    private final CallerCheck callers;
    private final ExpenseRepository expenses;
    private final ExpenseSettingsService settings;
    private final ExpenseFiles files;
    private final ExpenseViews views;
    private final ExpenseAudit audit;
    private final ExpenseNotifications notifications;
    private final Clock clock;

    public ExpenseCommandService(ExpenseLock lock, CallerCheck callers, ExpenseRepository expenses, ExpenseSettingsService settings, ExpenseFiles files, ExpenseViews views,
            ExpenseAudit audit, ExpenseNotifications notifications, Clock clock) {
        this.lock = lock;
        this.callers = callers;
        this.expenses = expenses;
        this.settings = settings;
        this.files = files;
        this.views = views;
        this.audit = audit;
        this.notifications = notifications;
        this.clock = clock;
    }

    /** AC-1.2, 1.3, 1.7: the same form (key, content and person) sent again gives the expense of the first time and does nothing. */
    @Transactional
    public Entered create(CurrentUser caller, String idempotencyKey, ExpenseForm form) {
        UUID key = RequestKeys.parse(idempotencyKey);
        lock.acquire();
        callers.requireStillAllowed(caller, Permission.EXPENSES_MANAGE);
        UUID member = caller.memberId();
        ExpenseCommand c = ExpenseRules.clean(form);
        String hash = hash(c, member);
        Expense known = expenses.findByRequestKey(key).orElse(null);
        if (known != null) {
            if (known.getRequestHash().equals(hash)) {
                return new Entered(views.details(known, member), false);
            }
            throw new HspException(ErrorCode.EXPENSE_ALREADY_SAVED, "The form key was used for another expense").with("expenseId", known.getId());
        }
        ExpenseRules.require(ExpenseRules.validate(c, BusinessTime.today(clock)));
        Instant now = now();
        Expense e = new Expense(member, now, key, hash);
        setFields(e, c);
        AfterSave after = ExpenseStatusPolicy.afterSave(null, settings.approvalRequired(), false);
        e.saved(after.status(), after.sent(), member, now);
        e = expenses.saveAndFlush(e); // the files need its id
        AttachResult attached = files.attach(e, c.fileIds(), member);
        audit.entered(e, attached.added());
        tellTheOthers(after, e);
        return new Entered(views.details(e, member), true);
    }

    @Transactional
    public ExpenseDetails change(CurrentUser caller, UUID id, ExpenseChange request) {
        lock.acquire();
        callers.requireStillAllowed(caller, Permission.EXPENSES_MANAGE);
        UUID member = caller.memberId();
        Expense e = load(id);
        boolean sender = e.isSender(member);
        ExpenseStatusPolicy.mayChange(e.getStatus(), sender).ifPresent(code -> {
            throw refusal(code, e);
        });
        LocalDate today = BusinessTime.today(clock);
        if (ExpenseRules.isTooOld(e.getExpenseDate(), today)) {
            throw refusal(ErrorCode.EXPENSE_TOO_OLD, e);
        }
        e.requireVersion(request.version());
        ExpenseCommand c = ExpenseRules.clean(request.form());
        ExpenseRules.require(ExpenseRules.validate(c, today));
        Before before = Before.of(e);
        AttachResult attached = files.attach(e, c.fileIds(), member);
        Instant now = now();
        setFields(e, c);
        AfterSave after = ExpenseStatusPolicy.afterSave(e.getStatus(), settings.approvalRequired(), sender);
        e.saved(after.status(), after.sent(), member, now);
        e.changed(member, now); // also when only a file changed, so the version always goes up
        expenses.saveAndFlush(e);
        audit.changed(before, e, attached);
        tellTheOthers(after, e);
        return views.details(e, member);
    }

    /** AC-4.5: final; the files stay (AC-2.11). */
    @Transactional
    public ExpenseDetails cancel(CurrentUser caller, UUID id, Long version, String reason) {
        lock.acquire();
        callers.requireStillAllowed(caller, Permission.EXPENSES_MANAGE);
        Expense e = load(id);
        ExpenseStatusPolicy.mayCancel(e.getStatus()).ifPresent(code -> {
            throw refusal(code, e);
        });
        e.requireVersion(version);
        e.cancel(ReasonRules.require("reason", reason), caller.memberId(), now());
        expenses.saveAndFlush(e);
        audit.cancelled(e);
        return views.details(e, caller.memberId());
    }

    @Transactional
    public ExpenseDetails approve(CurrentUser caller, UUID id, Long version) {
        Expense e = toDecide(caller, id, version);
        e.approve(caller.memberId(), now());
        expenses.saveAndFlush(e);
        audit.approved(e);
        notifications.decided(e);
        return views.details(e, caller.memberId());
    }

    @Transactional
    public ExpenseDetails reject(CurrentUser caller, UUID id, Long version, String reason) {
        Expense e = toDecide(caller, id, version);
        e.reject(ReasonRules.require("reason", reason), caller.memberId(), now());
        expenses.saveAndFlush(e);
        audit.rejected(e);
        notifications.decided(e);
        return views.details(e, caller.memberId());
    }

    /** The checks of both decisions: it still waits (AC-6.5, 6.7), somebody else sent it (BR-4), and it is what the person saw (AC-6.4). */
    private Expense toDecide(CurrentUser caller, UUID id, Long version) {
        lock.acquire();
        callers.requireStillAllowed(caller, Permission.EXPENSES_APPROVE);
        Expense e = load(id);
        ExpenseStatusPolicy.mayDecide(e.getStatus(), e.isSender(caller.memberId())).ifPresent(code -> {
            throw refusal(code, e);
        });
        e.requireVersion(version);
        return e;
    }

    private void tellTheOthers(AfterSave after, Expense e) {
        if (after.sent()) {
            notifications.approvalNeeded(e);
        }
    }

    private Expense load(UUID id) {
        return expenses.findById(id).orElseThrow(() -> new NotFoundException("Expense not found"));
    }

    /** The name in the answer goes only to a person who may change expenses (design 7.4); it is never logged. */
    private HspException refusal(ErrorCode code, Expense e) {
        String text = "Expense " + e.getId() + " is " + e.getStatus();
        if (code == ErrorCode.EXPENSE_SENDER_ONLY) {
            String sender = views.nameOf(e.getSenderMemberId());
            return new HspException(code, text, List.of(), sender).with("senderName", sender);
        }
        if (code == ErrorCode.EXPENSE_NOT_WAITING) {
            // not "status": a problem body has that field already, the HTTP status
            HspException refused = new HspException(code, text).with("expenseStatus", e.getStatus().name());
            return e.getStatus() == ExpenseStatus.RECORDED ? refused : refused.withDetail("error.EXPENSE_NOT_WAITING." + e.getStatus());
        }
        return new HspException(code, text);
    }

    private static void setFields(Expense e, ExpenseCommand c) {
        e.setFields(c.expenseDate(), c.category(), c.vendor(), c.amount(), c.description(), c.billNumber(), c.paymentMode(), c.paymentReference());
    }

    /** As exact as the database keeps it, so the first answer and every later one show the same time. */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    /** SHA-256 of the cleaned form and the person: another person with the same key never gets this one's expense. */
    private static String hash(ExpenseCommand c, UUID memberId) {
        String fileIds = c.fileIds().stream().map(String::valueOf).collect(Collectors.joining(","));
        return RequestKeys.sha256(c.expenseDate(), c.category(), c.vendor(), c.amount() == null ? null : c.amount().toPlainString(), c.description(), c.billNumber(), c.paymentMode(),
                c.paymentReference(), fileIds, memberId);
    }
}
