package com.hsp.statement.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.people.service.CallerCheck;
import com.hsp.statement.dto.BankAccountCreate;
import com.hsp.statement.dto.BankAccountItem;
import com.hsp.statement.dto.BankAccountList;
import com.hsp.statement.dto.BankAccountUpdate;
import com.hsp.statement.entity.BankAccount;
import com.hsp.statement.repository.BankAccountRepository;
import com.hsp.statement.repository.BankStatementRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The bank accounts of the society (F-012.1 US-1). A name is unique without regard to capitals; the unique index decides and {@code ConstraintErrors} gives
 * {@code BANK_ACCOUNT_NAME_USED}. The audit row names the changed fields, not their values.
 */
@Service
public class BankAccountService {

    static final int MOST = 20;

    private final BankAccountRepository accounts;
    private final BankStatementRepository statements;
    private final CallerCheck callers;
    private final AdvisoryLock locks;
    private final AuditLog audit;

    public BankAccountService(BankAccountRepository accounts, BankStatementRepository statements, CallerCheck callers, AdvisoryLock locks, AuditLog audit) {
        this.accounts = accounts;
        this.statements = statements;
        this.callers = callers;
        this.locks = locks;
        this.audit = audit;
    }

    /** The key of the advisory lock that saving a statement holds (D-4). Deleting the account takes it too, so no statement is saved to an account that is being deleted. */
    static String lockKey(UUID bankAccountId) {
        return "bank-statement:" + bankAccountId;
    }

    @Transactional(readOnly = true)
    public BankAccountList list() {
        Map<UUID, Long> counts = statements.countPerAccount().stream()
                .collect(Collectors.toMap(BankStatementRepository.PerAccount::bankAccountId, BankStatementRepository.PerAccount::statements));
        return new BankAccountList(accounts.findAllInOrder().stream().map(a -> item(a, counts.getOrDefault(a.getId(), 0L))).toList());
    }

    @Transactional
    public BankAccountItem create(CurrentUser caller, BankAccountCreate request) {
        locks.lock("bank-accounts:" + caller.societyId()); // for the count
        callers.requireStillAllowed(caller, Permission.PAYMENTS_MANAGE);
        if (accounts.count() >= MOST) {
            throw new HspException(ErrorCode.BANK_ACCOUNT_LIMIT, "The society has the most bank accounts", List.of(), MOST).with("most", MOST);
        }
        BankAccount account = accounts.saveAndFlush(new BankAccount(request.name(), request.last4()));
        record(account, "added", List.of());
        return item(account, 0);
    }

    @Transactional
    public BankAccountItem update(CurrentUser caller, UUID id, BankAccountUpdate request) {
        callers.requireStillAllowed(caller, Permission.PAYMENTS_MANAGE);
        BankAccount account = load(id);
        account.requireVersion(request.version());
        List<String> changed = new ArrayList<>();
        if (!account.getName().equals(request.name())) {
            changed.add("name");
        }
        if (!account.getLast4().equals(request.last4())) {
            changed.add("last4");
        }
        if (account.isActive() != request.active()) {
            changed.add("active");
        }
        if (!changed.isEmpty()) {
            account.change(request.name(), request.last4(), request.active());
            accounts.saveAndFlush(account);
            record(account, "changed", changed);
        }
        return item(account, statements.countByBankAccountId(id));
    }

    @Transactional
    public void delete(CurrentUser caller, UUID id, Long version) {
        locks.lock(lockKey(id));
        callers.requireStillAllowed(caller, Permission.PAYMENTS_MANAGE);
        BankAccount account = load(id);
        account.requireVersion(version);
        if (statements.countByBankAccountId(id) > 0) {
            throw new HspException(ErrorCode.BANK_ACCOUNT_HAS_STATEMENTS, "The bank account has statements");
        }
        accounts.delete(account);
        record(account, "deleted", List.of());
    }

    private BankAccount load(UUID id) {
        return accounts.findById(id).orElseThrow(() -> new NotFoundException("Bank account not found"));
    }

    private void record(BankAccount account, String what, List<String> fields) {
        audit.record(AuditAction.BANK_ACCOUNT_CHANGED, account.getSocietyId(), new AuditLog.Target("bank_account", account.getId()),
                fields.isEmpty() ? Map.of("change", what) : Map.of("change", what, "fields", fields));
    }

    private static BankAccountItem item(BankAccount a, long statements) {
        return new BankAccountItem(a.getId(), a.getName(), a.getLast4(), a.isActive(), a.getLayout() != null, statements, a.getVersion());
    }
}
