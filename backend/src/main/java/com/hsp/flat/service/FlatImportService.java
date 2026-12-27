package com.hsp.flat.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.spreadsheet.CellValue;
import com.hsp.common.spreadsheet.RowData;
import com.hsp.common.spreadsheet.SpreadsheetException;
import com.hsp.common.spreadsheet.SpreadsheetReader;
import com.hsp.common.spreadsheet.SpreadsheetWriter;
import com.hsp.common.text.TextRules;
import com.hsp.flat.dto.ImportCounts;
import com.hsp.flat.dto.ImportPreview;
import com.hsp.flat.dto.ImportResult;
import com.hsp.flat.dto.RowMessage;
import com.hsp.flat.entity.Flat;
import com.hsp.flat.entity.Wing;
import com.hsp.flat.repository.FlatRepository;
import com.hsp.flat.repository.WingRepository;
import com.hsp.flat.service.FlatImportPlan.Link;
import com.hsp.flat.service.FlatImportPlan.NewFlat;
import com.hsp.flat.service.FlatImportPlan.NewTenancy;
import com.hsp.flat.service.FlatImportPlan.NewWing;
import com.hsp.flat.service.LinkCommandService.ImportLink;
import com.hsp.flat.service.LinkCommandService.ImportTenancy;
import com.hsp.people.service.CallerCheck;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.society.service.SocietyService;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Import of wings, flats and residents from an {@code .xlsx} (F-003 US-11, ADR-010). The preview checks and saves nothing. The import
 * uploads the same file again with its hash and runs <b>everything again against the data as it is now</b>, in one transaction: all
 * or nothing (BR-13). One import per society at a time (try-lock, AC-11.9), then the society lock like every change of people and
 * links. People and links go through {@link ResidentAccessService} and {@link LinkCommandService}, so the invitation, the role sync
 * and the audit rows are the same code as on the screens. No message is sent (BR-17).
 */
@Service
public class FlatImportService {

    private static final Logger log = LoggerFactory.getLogger(FlatImportService.class);
    private static final String ERRORS_HEADER = "Errors";

    private final FlatImportValidator validator;
    private final WingRepository wings;
    private final FlatRepository flats;
    private final LinkCommandService commands;
    private final ResidentAccessService access;
    private final SocietyService societies;
    private final CallerCheck callers;
    private final AuditLog audit;
    private final AdvisoryLock advisory;
    private final MessageSource messages;
    private final long maxBytes;
    private final int maxFlatRows;
    private final int maxResidentRows;

    public FlatImportService(FlatImportValidator validator, WingRepository wings, FlatRepository flats, LinkCommandService commands,
            ResidentAccessService access, SocietyService societies, CallerCheck callers, AuditLog audit, AdvisoryLock advisory,
            MessageSource messages, @Value("${hsp.flat.import.max-file-bytes:5242880}") long maxBytes,
            @Value("${hsp.flat.import.max-flat-rows:2000}") int maxFlatRows, @Value("${hsp.flat.import.max-resident-rows:5000}") int maxResidentRows) {
        this.validator = validator;
        this.wings = wings;
        this.flats = flats;
        this.commands = commands;
        this.access = access;
        this.societies = societies;
        this.callers = callers;
        this.audit = audit;
        this.advisory = advisory;
        this.messages = messages;
        this.maxBytes = maxBytes;
        this.maxFlatRows = maxFlatRows;
        this.maxResidentRows = maxResidentRows;
    }

    // ------------------------------------------------------------------------------------------------------ template (AC-11.1)

    /** The template: instructions, a Flats and a Residents sheet with one example row each, and the hidden version marker. */
    public byte[] template() {
        Locale locale = LocaleContextHolder.getLocale();
        List<List<Object>> lines = new ArrayList<>();
        for (int i = 1; i <= 14; i++) {
            String line = messages.getMessage("import.template.line" + i, null, "", locale);
            if (line != null && !line.isEmpty()) {
                lines.add(List.of(line));
            }
        }
        List<List<Object>> flatExample = List.of(java.util.Arrays.<Object>asList(FlatSheets.EXAMPLE, "Orchid Tower", "302", 3, "2BHK", "Residential", 850.5, "SC-1042", "Y"));
        List<List<Object>> residentExample = List.of(java.util.Arrays.<Object>asList(FlatSheets.EXAMPLE, "302", "Owner", null, "Asha Rao", "9876543210",
                "asha@example.com", "Y", "01-04-2020", null, null, null));
        return write(List.of(
                new SpreadsheetWriter.Sheet(FlatSheets.INSTRUCTIONS, List.of(messages.getMessage("import.template.title", null, "Instructions", locale)), lines, false, List.of(110)),
                new SpreadsheetWriter.Sheet(FlatSheets.FLATS, FlatSheets.FLAT_HEADERS, flatExample, false, List.of(14, 20, 12, 8, 14, 14, 14, 24, 28)),
                new SpreadsheetWriter.Sheet(FlatSheets.RESIDENTS, FlatSheets.RESIDENT_HEADERS, residentExample, false,
                        List.of(14, 12, 18, 16, 24, 16, 26, 14, 14, 16, 16, 18)),
                marker()));
    }

    static SpreadsheetWriter.Sheet marker() {
        return new SpreadsheetWriter.Sheet("_hsp", List.of(), List.of(List.of(FlatSheets.MARKER)), true, List.of());
    }

    // ------------------------------------------------------------------------------------------------------ preview (AC-11.2)

    /** Checks the file and saves nothing. Refused before any row is read when the file cannot be a template (E-11). */
    @Transactional(readOnly = true)
    public ImportPreview preview(CurrentUser caller, String fileName, byte[] data) {
        SpreadsheetReader.Result file = read(data);
        return preview(fileName, data, validator.validate(file));
    }

    private ImportPreview preview(String fileName, byte[] data, FlatImportPlan plan) {
        return new ImportPreview(cleanName(fileName), sha256(data), plan.ignoredSheets, plan.counts(), plan.errorCount(), plan.warningCount(),
                first(plan.errors()), first(plan.warnings()), plan.canImport());
    }

    private static List<RowMessage> first(List<RowMessage> all) {
        return all.size() <= FlatImportValidator.MAX_MESSAGES ? all : new ArrayList<>(all.subList(0, FlatImportValidator.MAX_MESSAGES));
    }

    // ------------------------------------------------------------------------------------------------------ error file (AC-11.3)

    /** The file back with an "Errors" column on both sheets, in the language of the request; the rows keep their numbers. */
    @Transactional(readOnly = true)
    public byte[] errorFile(CurrentUser caller, byte[] data) {
        SpreadsheetReader.Result file = read(data);
        FlatImportPlan plan = validator.validate(file);
        Locale locale = LocaleContextHolder.getLocale();
        Map<String, List<String>> text = new HashMap<>();
        for (RowMessage m : plan.errors()) {
            text.computeIfAbsent(m.sheet() + "#" + m.row(), k -> new ArrayList<>()).add(m.column() + ": " + messageText(m, locale));
        }
        List<SpreadsheetWriter.Sheet> sheets = new ArrayList<>();
        sheets.add(errorSheet(FlatSheets.FLATS, FlatSheets.FLAT_HEADERS, file.sheets().get(FlatSheets.FLATS), text));
        sheets.add(errorSheet(FlatSheets.RESIDENTS, FlatSheets.RESIDENT_HEADERS, file.sheets().get(FlatSheets.RESIDENTS), text));
        sheets.add(marker());
        return write(sheets);
    }

    private SpreadsheetWriter.Sheet errorSheet(String name, List<String> headers, List<RowData> rows, Map<String, List<String>> text) {
        List<String> all = new ArrayList<>(headers);
        all.add(ERRORS_HEADER);
        List<List<Object>> out = new ArrayList<>();
        int expected = 2;
        for (RowData row : rows) {
            while (expected < row.rowNumber()) {
                out.add(List.of());
                expected++;
            }
            List<Object> values = new ArrayList<>();
            for (int c = 0; c < headers.size(); c++) {
                CellValue cell = row.cell(c);
                values.add(cell.formula() ? "(formula)" : cell.date() != null ? cell.date() : cell.text());
            }
            List<String> errors = text.get(name + "#" + row.rowNumber());
            values.add(errors == null ? null : String.join(" | ", errors));
            out.add(values);
            expected++;
        }
        return new SpreadsheetWriter.Sheet(name, all, out);
    }

    private String messageText(RowMessage m, Locale locale) {
        Object[] args = m.params().values().toArray();
        return messages.getMessage(m.messageKey(), args, m.messageKey(), locale);
    }

    // ------------------------------------------------------------------------------------------------------ import (AC-11.4, 11.9, 11.11)

    @Transactional(timeout = 120)
    public ImportResult importFile(CurrentUser caller, String fileName, byte[] data, String fileHash) {
        long started = System.nanoTime();
        UUID societyId = caller.societyId();
        if (!advisory.tryLock("flat-import:" + societyId)) {
            throw new HspException(ErrorCode.IMPORT_RUNNING, "Another import of this society is running");
        }
        societies.lock(societyId);
        callers.requireStillAllowed(caller, Permission.FLATS_IMPORT);
        if (fileHash == null || !sha256(data).equalsIgnoreCase(fileHash.strip())) {
            throw new HspException(ErrorCode.IMPORT_FILE_CHANGED, "The file is not the one that was checked");
        }
        FlatImportPlan plan = validator.validate(read(data));
        if (plan.errorCount() > 0) {
            throw new HspException(ErrorCode.IMPORT_HAS_ERRORS, "The file has errors", List.of()).with("preview", preview(fileName, data, plan));
        }
        execute(caller, plan);
        ImportCounts counts = plan.counts();
        long ms = (System.nanoTime() - started) / 1_000_000;
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("fileName", cleanName(fileName));
        detail.put("fileHash", sha256(data));
        detail.put("counts", counts);
        detail.put("durationMs", ms);
        audit.record(AuditAction.IMPORT, societyId, new AuditLog.Target("flat_import", null), detail);
        log.info("Flat import done wings={} flats={} people={} links={} durationMs={}", counts.newWings(), counts.newFlats(), counts.newPeople(), counts.newLinks(), ms);
        return new ImportResult(counts, ms);
    }

    private void execute(CurrentUser caller, FlatImportPlan plan) {
        UUID societyId = caller.societyId();
        Map<String, Wing> wingByKey = new HashMap<>();
        wings.findAll().forEach(w -> wingByKey.put(w.getCode().toLowerCase(Locale.ROOT), w));
        for (Map.Entry<String, NewWing> e : plan.wings.entrySet()) {
            Wing wing = wings.save(new Wing(e.getValue().code(), e.getValue().name()));
            wingByKey.put(e.getKey(), wing);
        }
        wings.flush();
        for (Wing wing : wingByKey.values()) {
            if (plan.wings.containsKey(wing.getCode().toLowerCase(Locale.ROOT))) {
                audit.record(AuditAction.WING_CREATED, societyId, new AuditLog.Target("wing", wing.getId()), Map.of("code", wing.getCode(), "via", "import"));
            }
        }
        Map<String, Flat> flatByKey = new HashMap<>();
        Set<UUID> existed = new java.util.HashSet<>();
        for (Flat f : flats.findAllWithWing()) {
            flatByKey.put(f.getWing().getCode().toLowerCase(Locale.ROOT) + "|" + f.getNumber().toLowerCase(Locale.ROOT), f);
            existed.add(f.getId());
        }
        List<Flat> created = new ArrayList<>();
        for (NewFlat n : plan.flats) {
            Flat flat = flats.save(new Flat(wingByKey.get(n.wingKey()), n.number(), n.floor(), n.type(), n.use(), n.area(), n.shareCertificateNo(), n.ownerLivesHere()));
            flatByKey.put(n.wingKey() + "|" + n.number().toLowerCase(Locale.ROOT), flat);
            created.add(flat);
        }
        flats.flush();
        for (Flat flat : created) {
            audit.record(AuditAction.FLAT_CREATED, societyId, new AuditLog.Target("flat", flat.getId()), Map.of("label", flat.getLabel(), "via", "import"));
        }
        Map<String, UUID> people = new HashMap<>();
        List<ImportLink> items = new ArrayList<>();
        for (Link link : plan.links) {
            UUID memberId = link.existingMemberId();
            if (memberId == null) {
                memberId = people.get(link.mobile().e164());
                if (memberId == null) {
                    memberId = access.inviteResidentUnchecked(caller, link.name(), link.mobile(), EmailAddress.of(link.email()), link.kind().relation.role()).memberId();
                    people.put(link.mobile().e164(), memberId);
                }
            }
            items.add(new ImportLink(flatByKey.get(link.flatKey()), memberId, link.name(), link.kind().relation, link.kind().household,
                    link.kind().relation == com.hsp.flat.entity.LinkRelation.FAMILY ? link.familyRelation() : null, link.primary(), link.movedIn()));
        }
        List<ImportTenancy> tenancies = new ArrayList<>();
        for (NewTenancy t : plan.tenancies) {
            tenancies.add(new ImportTenancy(flatByKey.get(t.flatKey()), t.movedIn(), t.agreementStart(), t.agreementEnd(), t.police()));
        }
        commands.importLinks(caller, tenancies, items, existed, people.values().stream().collect(java.util.stream.Collectors.toSet()));
    }

    // ------------------------------------------------------------------------------------------------------ helpers

    /** Reads the file with the limits of the settings; a file that is no template is 400 with a reason, a big one 413. */
    SpreadsheetReader.Result read(byte[] data) {
        try {
            return SpreadsheetReader.read(data, maxBytes, FlatSheets.MARKER, List.of(FlatSheets.flatsSpec(maxFlatRows), FlatSheets.residentsSpec(maxResidentRows)));
        } catch (SpreadsheetException e) {
            if (e.reason() == SpreadsheetException.Reason.TOO_LARGE) {
                throw new HspException(ErrorCode.FILE_TOO_LARGE, "Import file too large").with("maxBytes", maxBytes);
            }
            log.debug("Import file refused reason={}", e.reason());
            throw new HspException(ErrorCode.IMPORT_FILE_INVALID, "Import file refused: " + e.reason()).with("reason", e.reason().name());
        }
    }

    private static byte[] write(List<SpreadsheetWriter.Sheet> sheets) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            SpreadsheetWriter.write(out, sheets);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The file name for an answer and an audit row: no control characters, no path, at most 100 characters. */
    static String cleanName(String name) {
        String n = name == null ? "" : name.strip();
        int slash = Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\'));
        n = TextRules.replaceUnsafe(slash >= 0 ? n.substring(slash + 1) : n);
        return n.length() > 100 ? n.substring(0, 100) : n;
    }
}
