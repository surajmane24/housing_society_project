package com.hsp.expense.service;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.expense.dto.ExpenseSettingsView;
import com.hsp.expense.entity.ExpenseSettings;
import com.hsp.expense.repository.ExpenseSettingsRepository;
import com.hsp.people.service.CallerCheck;
import com.hsp.people.service.NotificationContacts;
import com.hsp.society.service.SocietyService;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** "Expenses need approval by a second person" (F-007 US-5). A change touches no expense (AC-5.4, 5.5) and the other Admins and Treasurers are told (B-060). */
@Service
public class ExpenseSettingsService {

    private static final Set<Role> APPROVERS = Set.of(Role.SOCIETY_ADMIN, Role.TREASURER);
    private static final int NEEDED = 2;

    private final ExpenseSettingsRepository settings;
    private final SocietyService societies;
    private final ExpenseLock lock;
    private final CallerCheck callers;
    private final NotificationContacts members;
    private final ExpenseAudit audit;
    private final ExpenseNotifications notifications;

    public ExpenseSettingsService(ExpenseSettingsRepository settings, SocietyService societies, ExpenseLock lock, CallerCheck callers, NotificationContacts members, ExpenseAudit audit,
            ExpenseNotifications notifications) {
        this.settings = settings;
        this.societies = societies;
        this.lock = lock;
        this.callers = callers;
        this.members = members;
        this.audit = audit;
        this.notifications = notifications;
    }

    /** Off until somebody saved the setting (AC-5.1). A save of an expense asks this after {@link ExpenseLock} (trap 1). */
    @Transactional(readOnly = true)
    public boolean approvalRequired() {
        return settings.findFirstBy().map(ExpenseSettings::isApprovalRequired).orElse(false);
    }

    @Transactional(readOnly = true)
    public ExpenseSettingsView get() {
        return view(settings.findFirstBy());
    }

    /**
     * Two locks, always in this order: the society's, which every change of a person's role or status takes, so the two approvers are still there
     * at the end; then the one of the expenses, so no save of an expense runs on the old value.
     *
     * @param version the version the person saw, null when the setting was never saved
     */
    @Transactional
    public ExpenseSettingsView save(CurrentUser caller, boolean approvalRequired, Long version) {
        societies.lock(SocietyContext.require());
        lock.acquire();
        callers.requireStillAllowed(caller, Permission.EXPENSE_SETTINGS_MANAGE);
        Optional<ExpenseSettings> existing = settings.findFirstBy();
        if (existing.isPresent() != (version != null)) {
            throw new HspException(ErrorCode.CONCURRENT_MODIFICATION, "Expense settings changed or never saved");
        }
        existing.ifPresent(s -> s.requireVersion(version));
        boolean before = existing.map(ExpenseSettings::isApprovalRequired).orElse(false);
        if (approvalRequired == before) {
            return view(existing);
        }
        if (approvalRequired && approvers() < NEEDED) {
            throw new HspException(ErrorCode.APPROVAL_NEEDS_TWO, "Fewer than two approvers");
        }
        ExpenseSettings s = existing.orElseGet(ExpenseSettings::new);
        s.setApprovalRequired(approvalRequired);
        s = settings.saveAndFlush(s);
        UUID change = audit.settingsChanged(s, before);
        notifications.approvalSwitched(change, approvalRequired, s.getUpdatedAt(), caller.memberId(), nameOf(caller.memberId()), members.membersWithRoles(APPROVERS));
        return view(Optional.of(s));
    }

    private String nameOf(UUID memberId) {
        return members.contacts(List.of(memberId)).get(memberId).name();
    }

    private int approvers() {
        return members.membersWithRoles(APPROVERS).size();
    }

    private ExpenseSettingsView view(Optional<ExpenseSettings> row) {
        return new ExpenseSettingsView(row.map(ExpenseSettings::isApprovalRequired).orElse(false), row.map(ExpenseSettings::getVersion).orElse(null), approvers());
    }
}
