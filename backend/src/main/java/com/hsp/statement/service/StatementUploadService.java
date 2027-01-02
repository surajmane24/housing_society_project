package com.hsp.statement.service;

import com.hsp.billing.service.ReferenceKey;
import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.entity.ValuesPerCall;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.spreadsheet.CellValue;
import com.hsp.common.spreadsheet.RowData;
import com.hsp.common.text.TextRules;
import com.hsp.common.web.RequestKeys;
import com.hsp.people.service.CallerCheck;
import com.hsp.statement.dto.PreviewRows;
import com.hsp.statement.dto.PreviewRowsRequest;
import com.hsp.statement.dto.RawRow;
import com.hsp.statement.dto.ReadCounts;
import com.hsp.statement.dto.ReadLine;
import com.hsp.statement.dto.SkippedRows;
import com.hsp.statement.dto.StatementPreview;
import com.hsp.statement.dto.StatementPreview.LayoutSource;
import com.hsp.statement.dto.StatementWarning;
import com.hsp.statement.entity.BankAccount;
import com.hsp.statement.entity.BankStatement;
import com.hsp.statement.entity.StatementLine;
import com.hsp.statement.matching.LineTexts;
import com.hsp.statement.reading.ReadRow;
import com.hsp.statement.reading.ReadStatement;
import com.hsp.statement.reading.StatementFiles;
import com.hsp.statement.reading.StatementFiles.Refusal;
import com.hsp.statement.reading.StatementFiles.StatementFile;
import com.hsp.statement.reading.StatementLayout;
import com.hsp.statement.reading.StatementLayouts;
import com.hsp.statement.reading.StatementLayouts.Found;
import com.hsp.statement.reading.StatementLayouts.Remembered;
import com.hsp.statement.reading.StatementRows;
import com.hsp.statement.repository.BankAccountRepository;
import com.hsp.statement.repository.BankStatementRepository;
import com.hsp.statement.repository.StatementLineRepository;
import com.hsp.statement.repository.StatementLineRepository.KeyOf;
import com.hsp.statement.service.LineKeys.Keyed;
import jakarta.validation.Validator;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Looking at a file and saving it (F-012.1 US-2 to US-4, D-3). Looking stores nothing. Saving reads the same file again, keeps the new lines of money in and never the file,
 * remembers the columns for the bank account and matches the lines. The file is read under {@link StatementFileGate} before the transaction begins.
 */
@Service
public class StatementUploadService {

    private static final int SAMPLE = 10;
    private static final int TOP = 40;
    private static final int CELL = 120;
    private static final int BATCH = 50;
    private static final int FILE_NAME = 80;
    private static final DateTimeFormatter DAY_FIRST = DateTimeFormatter.ofPattern("dd/MM/uuuu");

    /** @param created false when the same press came again */
    public record Saved(UUID statementId, boolean created) {}

    /** What a person sends with the file to save it. */
    public record Upload(UUID bankAccountId, String fileName, byte[] data, String fileHash, String layout, boolean accountDigitsConfirmed) {
        @Override
        public String toString() {
            return "Upload[" + bankAccountId + "]";
        }
    }

    private final BankAccountRepository accounts;
    private final BankStatementRepository statements;
    private final StatementLineRepository lines;
    private final StatementFileGate gate;
    private final StatementProperties properties;
    private final LineKeys keys;
    private final AdvisoryLock locks;
    private final CallerCheck callers;
    private final AuditLog audit;
    private final LineChanges changes;
    private final StatementMatchService matching;
    private final Validator validator;
    private final JsonMapper json;
    private final Clock clock;

    public StatementUploadService(BankAccountRepository accounts, BankStatementRepository statements, StatementLineRepository lines, StatementFileGate gate, StatementProperties properties, LineKeys keys,
            AdvisoryLock locks, CallerCheck callers, AuditLog audit, LineChanges changes, StatementMatchService matching, Validator validator, JsonMapper json, Clock clock) {
        this.accounts = accounts;
        this.statements = statements;
        this.lines = lines;
        this.gate = gate;
        this.properties = properties;
        this.keys = keys;
        this.locks = locks;
        this.callers = callers;
        this.audit = audit;
        this.changes = changes;
        this.matching = matching;
        this.validator = validator;
        this.json = json;
        this.clock = clock;
    }

    // ------------------------------------------------------------------------------------------------------------------ looking

    /** @param layoutText the columns a person chose, or null for what HSP finds */
    public StatementPreview preview(UUID bankAccountId, byte[] data, String layoutText) {
        BankAccount account = active(bankAccountId);
        StatementLayout given = layoutText == null || layoutText.isBlank() ? null : layout(layoutText);
        return gate.read(() -> preview(account, data, given));
    }

    private StatementPreview preview(BankAccount account, byte[] data, StatementLayout given) {
        StatementFile file = StatementFiles.read(data, properties.gridLimits());
        List<RowData> rows = file.grid().rows();
        String hash = RequestKeys.fileHash(data);
        Found found = given == null ? StatementLayouts.find(rows, remembered(account)) : null;
        StatementLayout layout = given == null ? found.layout() : given;
        RowData headingRow = layout == null ? null : row(rows, layout.headingRow());
        List<StatementWarning> warnings = new ArrayList<>();
        if (file.grid().otherSheets()) {
            warnings.add(StatementWarning.of(StatementWarning.Code.OTHER_SHEETS_IGNORED));
        }
        if (found != null && found.changed()) {
            warnings.add(StatementWarning.of(StatementWarning.Code.LAYOUT_CHANGED));
        }
        if (headingRow == null) {
            return new StatementPreview(hash, file.type(), null, LayoutSource.CHOOSE_ROW, List.of(), rows.stream().filter(r -> r.rowNumber() <= TOP).map(StatementUploadService::raw).toList(), List.of(),
                    List.of(), null, null, null, warnings);
        }
        ReadStatement read = StatementRows.read(rows, layout, properties.maxRows(), account.getLast4());
        List<Keyed> in = keys.of(account.getId(), read.moneyIn());
        int known = known(account.getId(), in).size();
        if (read.otherAccount()) {
            warnings.add(StatementWarning.of(StatementWarning.Code.ACCOUNT_DIGITS_DIFFER));
        }
        if (read.balanceBreak() != null) {
            warnings.add(new StatementWarning(StatementWarning.Code.BALANCE_BREAK, read.balanceBreak(), null));
        }
        if (in.isEmpty()) {
            warnings.add(StatementWarning.of(StatementWarning.Code.NO_MONEY_IN));
        }
        int repeats = repeats(in);
        if (repeats > 0) {
            warnings.add(new StatementWarning(StatementWarning.Code.REFERENCE_REPEATS, null, repeats));
        }
        ReadCounts counts = new ReadCounts(read.rows().size(), in.size(), read.moneyInSum(), read.moneyOut().size(), read.moneyOutSum(),
                read.skipped().entrySet().stream().map(e -> new SkippedRows(e.getKey(), e.getValue().size(), e.getValue().stream().limit(SAMPLE).toList())).toList(), known, in.size() - known);
        return new StatementPreview(hash, file.type(), layout, given == null ? LayoutSource.valueOf(found.source().name()) : LayoutSource.GIVEN, raw(headingRow).cells(), List.of(),
                rows.stream().filter(r -> r.rowNumber() > headingRow.rowNumber()).limit(SAMPLE).map(StatementUploadService::raw).toList(), read.rows().stream().limit(SAMPLE).map(ReadLine::of).toList(), counts,
                read.from(), read.to(), warnings);
    }

    /** E6: the sample rows with other columns; no file, no database. */
    public PreviewRows previewRows(PreviewRowsRequest request) {
        check(request.layout());
        List<ReadLine> out = new ArrayList<>();
        for (PreviewRowsRequest.Cells row : request.rows()) {
            out.add(ReadLine.of(StatementRows.row(new RowData(out.size() + 1, row.cells().stream().map(c -> new CellValue(c, null, false)).toList()), request.layout())));
        }
        return new PreviewRows(out);
    }

    /** 13.2, 16.9: lines that share their reference, whatever zeros or letters stand in front of it, with another line of the file; HSP will ask about each. */
    private static int repeats(List<Keyed> in) {
        Map<String, Integer> uses = new HashMap<>();
        in.stream().map(k -> LineTexts.of(k.row().text(), k.row().reference()).reference()).filter(Objects::nonNull).map(ReferenceKey::key).forEach(r -> uses.merge(r, 1, Integer::sum));
        return uses.values().stream().filter(n -> n > 1).mapToInt(Integer::intValue).sum();
    }

    // ------------------------------------------------------------------------------------------------------------------- saving

    /** AC-4.1, AC-4.2. The same press twice gives the same statement; the same file twice gives a statement without lines. */
    public Saved save(CurrentUser caller, String idempotencyKey, Upload upload) {
        UUID pressed = RequestKeys.parse(idempotencyKey);
        active(upload.bankAccountId());
        StatementLayout layout = layout(upload.layout());
        String hash = RequestKeys.fileHash(upload.data());
        if (upload.fileHash() == null || !hash.equalsIgnoreCase(upload.fileHash().strip())) {
            throw new HspException(ErrorCode.STATEMENT_FILE_CHANGED, "Not the file that was looked at");
        }
        // the key belongs to what is saved with it: the same key with another file is another statement and never the silent answer "saved"
        UUID requestKey = UUID.nameUUIDFromBytes(RequestKeys.sha256(pressed, upload.bankAccountId(), hash, json.writeValueAsString(layout)).getBytes(StandardCharsets.US_ASCII));
        ToSave file = gate.read(() -> read(upload.data(), layout));
        return changes.run(() -> store(caller, upload, requestKey, layout, file));
    }

    private record ToSave(ReadRows rows, List<String> headings) {}

    /** Without the last digits of the account: those are compared in the transaction, with the account as it is then. */
    private record ReadRows(List<RowData> above, ReadStatement read) {}

    private ToSave read(byte[] data, StatementLayout layout) {
        List<RowData> rows = StatementFiles.read(data, properties.gridLimits()).grid().rows();
        RowData heading = row(rows, layout.headingRow());
        if (heading == null || StatementRows.row(heading, layout).problem() == null) { // a row with a date and money is a transaction; its text must not be remembered as a heading
            throw StatementFiles.refused(Refusal.NO_HEADINGS);
        }
        ReadStatement read = StatementRows.read(rows, layout, properties.maxRows(), null);
        return new ToSave(new ReadRows(rows.stream().filter(r -> r.rowNumber() <= layout.headingRow()).toList(), read), StatementLayouts.headings(heading));
    }

    private Saved store(CurrentUser caller, Upload upload, UUID requestKey, StatementLayout layout, ToSave file) {
        if (!locks.tryLock(BankAccountService.lockKey(upload.bankAccountId()))) {
            throw new HspException(ErrorCode.STATEMENT_UPLOAD_BUSY, "A statement of this bank account is being saved");
        }
        changes.lock(caller.societyId());
        callers.requireStillAllowed(caller, Permission.PAYMENTS_MANAGE);
        Optional<BankStatement> before = statements.findByRequestKey(requestKey);
        if (before.isPresent()) {
            return new Saved(before.get().getId(), false);
        }
        BankAccount account = active(upload.bankAccountId());
        if (!upload.accountDigitsConfirmed() && StatementRows.read(file.rows().above(), layout, 0, account.getLast4()).otherAccount()) {
            throw new HspException(ErrorCode.STATEMENT_ACCOUNT_DIGITS, "The file names another account number");
        }
        ReadStatement read = file.rows().read();
        List<Keyed> in = keys.of(account.getId(), read.moneyIn());
        Set<KeyOf> known = known(account.getId(), in);
        int skipped = read.skipped().values().stream().mapToInt(List::size).sum();
        BankStatement statement = statements.saveAndFlush(new BankStatement(account.getId(), fileName(upload.fileName()), new BankStatement.Period(read.from(), read.to()),
                new BankStatement.Counts(read.rows().size(), skipped, known.size()), caller.memberId(), clock.instant(), requestKey));
        List<StatementLine> fresh = in.stream().filter(k -> !known.contains(new KeyOf(k.key(), k.occurrence()))).map(k -> line(statement, k)).toList();
        for (int i = 0; i < fresh.size(); i += BATCH) {
            lines.saveAll(fresh.subList(i, Math.min(fresh.size(), i + BATCH)));
        }
        lines.flush();
        matching.rematchWithTwins(account.getId(), fresh, fresh.stream().map(StatementLine::usedReference).toList());
        remember(account, new Remembered(layout, file.headings()));
        audit.record(AuditAction.STATEMENT_UPLOADED, caller.societyId(), new AuditLog.Target("bank_statement", statement.getId()),
                Map.of("rows", read.rows().size(), "skipped", skipped, "newLines", fresh.size(), "knownLines", known.size()));
        return new Saved(statement.getId(), true);
    }

    private static StatementLine line(BankStatement statement, Keyed k) {
        ReadRow r = k.row();
        LineTexts t = LineTexts.of(r.text(), r.reference());
        return new StatementLine(statement, r.rowNumber(), r.date(), r.moneyIn(), k.key(), k.occurrence(),
                new StatementLine.Texts(TextRules.cut(r.text(), LineTexts.STORED), t.reference(), t.payerName(), t.upiId(), t.kind(), t.mode()));
    }

    /** C-13: a file name from a bank often holds the account number. */
    private static String fileName(String sent) {
        String name = TextRules.fileName(sent, 1_000).replaceAll("[0-9]{5,}", "#").strip();
        return name.isEmpty() ? "-" : TextRules.cut(name, FILE_NAME);
    }

    /** Headings only, and no long number in them: a row above the headings may name the account (AC-1.1). */
    private void remember(BankAccount account, Remembered layout) {
        String text = json.writeValueAsString(new Remembered(layout.layout(), layout.headings().stream().map(h -> h.replaceAll("[0-9]{5,}", "#")).toList()));
        if (!Objects.equals(remembered(account), json.readValue(text, Remembered.class))) {
            account.rememberLayout(text);
            accounts.save(account);
        }
    }

    private Remembered remembered(BankAccount account) {
        return account.getLayout() == null ? null : json.readValue(account.getLayout(), Remembered.class);
    }

    private Set<KeyOf> known(UUID account, List<Keyed> in) {
        List<String> all = in.stream().map(Keyed::key).distinct().toList();
        Set<KeyOf> stored = new HashSet<>();
        for (int i = 0; i < all.size(); i += ValuesPerCall.MOST) {
            stored.addAll(lines.findKnown(account, all.subList(i, Math.min(all.size(), i + ValuesPerCall.MOST))));
        }
        Set<KeyOf> known = new HashSet<>();
        in.stream().map(k -> new KeyOf(k.key(), k.occurrence())).filter(stored::contains).forEach(known::add);
        return known;
    }

    // ------------------------------------------------------------------------------------------------------------------ helpers

    private BankAccount active(UUID id) {
        BankAccount account = accounts.findById(id).orElseThrow(() -> new NotFoundException("Bank account not found"));
        if (!account.isActive()) {
            throw new HspException(ErrorCode.BANK_ACCOUNT_INACTIVE, "The bank account is switched off");
        }
        return account;
    }

    /** From a form field, so the checks of a JSON body are made here. What was sent is in no text of an exception. */
    private StatementLayout layout(String text) {
        StatementLayout layout;
        try {
            layout = text == null ? null : json.readValue(text, StatementLayout.class);
        } catch (JacksonException e) {
            layout = null;
        }
        if (layout == null) {
            throw invalid(List.of(new FieldViolation("layout", "validation.invalid")));
        }
        List<FieldViolation> violations = validator.validate(layout).stream().map(v -> new FieldViolation("layout." + v.getPropertyPath(), "validation.invalid")).toList();
        if (!violations.isEmpty()) {
            throw invalid(violations);
        }
        check(layout);
        return layout;
    }

    private void check(StatementLayout layout) {
        List<FieldViolation> problems = layout.problems(properties.maxColumns()).stream().map(p -> new FieldViolation("layout." + p.field(), p.messageKey())).toList();
        if (!problems.isEmpty()) {
            throw invalid(problems);
        }
    }

    private static HspException invalid(List<FieldViolation> fields) {
        return new HspException(ErrorCode.STATEMENT_LAYOUT_INVALID, "The layout is not complete", fields);
    }

    private static RowData row(List<RowData> rows, int number) {
        return rows.stream().filter(r -> r.rowNumber() == number).findFirst().orElse(null);
    }

    private static RawRow raw(RowData r) {
        return new RawRow(r.rowNumber(), r.cells().stream().map(StatementUploadService::raw).toList());
    }

    /** A formula is never shown with a value: HSP did not work it out (AC-3.5). */
    private static String raw(CellValue c) {
        String text = c.formula() ? "=" : c.date() != null ? DAY_FIRST.format(c.date()) : c.text();
        return text == null ? "" : TextRules.cut(TextRules.neutralise(text, false).text(), CELL);
    }
}
