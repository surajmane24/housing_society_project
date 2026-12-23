package com.hsp.expense.service;

import com.hsp.common.error.NotFoundException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.storage.AttachResult;
import com.hsp.common.storage.FileContent;
import com.hsp.common.storage.FileKind;
import com.hsp.common.storage.FilePolicy;
import com.hsp.common.storage.FileStorageService;
import com.hsp.common.storage.OwnerRef;
import com.hsp.common.storage.StoredFileInfo;
import com.hsp.expense.entity.Expense;
import com.hsp.expense.repository.ExpenseRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * The bill files of expenses (F-007 US-2) on top of the file store. {@link #upload} and {@link #download} call the storage, so this class has no
 * transaction of its own (trap 4). Who may ask is decided before: {@code EXPENSES_MANAGE} or {@code EXPENSES_VIEW} at the endpoint, the
 * society by the lookup of the expense.
 */
@Service
public class ExpenseFiles {

    /** BR-12. */
    public static final FilePolicy BILLS = FilePolicy.of("EXPENSE_BILL").kinds(FileKind.JPEG, FileKind.PNG, FileKind.PDF)
            .maxBytes(5 * 1024 * 1024).maxPerOwner(5).maxPixels(50_000_000).maxSide(2000).maxPendingPerUploader(20).build();
    public static final String OWNER_TYPE = "EXPENSE";

    /** A file with the name made for its download: {@code expense-2026-12-23-1.pdf} (AC-2.5). */
    public record Download(FileContent content, String fileName) {}

    private final FileStorageService storage;
    private final ExpenseRepository expenses;

    public ExpenseFiles(FileStorageService storage, ExpenseRepository expenses) {
        this.storage = storage;
        this.expenses = expenses;
    }

    public StoredFileInfo upload(CurrentUser caller, byte[] bytes) {
        return storage.upload(BILLS, caller, bytes);
    }

    /** Takes back an own file that no expense uses; any other id is not found. */
    public void discard(CurrentUser caller, UUID fileId) {
        storage.discard(BILLS, caller, fileId);
    }

    /** In any status of the expense (AC-2.11). */
    public Download download(UUID expenseId, UUID fileId) {
        Expense e = expenses.findById(expenseId).orElseThrow(() -> new NotFoundException("Expense not found"));
        FileContent c = storage.read(owner(expenseId), fileId);
        return new Download(c, "expense-" + e.getExpenseDate() + "-" + c.info().position() + "." + c.info().kind().extension());
    }

    /** In the transaction of the save, under {@link ExpenseLock}: the expense has exactly these files afterwards. */
    AttachResult attach(Expense e, List<UUID> fileIds, UUID memberId) {
        return storage.attach(BILLS, owner(e.getId()), fileIds, memberId);
    }

    List<StoredFileInfo> of(Expense e) {
        return storage.filesOf(owner(e.getId()));
    }

    Map<UUID, Integer> counts(Collection<UUID> expenseIds) {
        return storage.countsOf(OWNER_TYPE, expenseIds);
    }

    private static OwnerRef owner(UUID expenseId) {
        return OwnerRef.of(OWNER_TYPE, expenseId);
    }
}
