package com.hsp.flat.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.export.ExportGate;
import com.hsp.common.export.ExportKind;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.spreadsheet.SpreadsheetWriter;
import com.hsp.flat.entity.Flat;
import com.hsp.flat.entity.FlatLink;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.entity.Tenancy;
import com.hsp.flat.repository.FlatLinkRepository;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.people.service.ResidentAccessService.MemberSummary;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Export of the flats and their current residents to {@code .xlsx} (F-003 US-12, ADR-010): the two sheets of the import template with
 * the same columns, so the file imports into an empty society without errors (AC-12.3). Every text is a string cell and a text that
 * starts with {@code =}, {@code +}, {@code -}, {@code @}, a tab or a carriage return gets the quote prefix (AC-12.2, O-F3-1), in every
 * column. It has the limits of every export (B-085: {@link ExportGate#guard}). Full mobile numbers only for a caller with {@code PEOPLE_VIEW_MOBILE}, masked ones for anybody else (AC-12.4). One audit
 * row with the counts. The e-mail column stays empty: the flat module never reads a person's e-mail.
 */
@Service
public class FlatExportService {

    private final FlatQueryService query;
    private final FlatLinkRepository links;
    private final ResidentAccessService access;
    private final AuditLog audit;
    private final ExportGate gate;

    public FlatExportService(FlatQueryService query, FlatLinkRepository links, ResidentAccessService access, AuditLog audit, ExportGate gate) {
        this.gate = gate;
        this.query = query;
        this.links = links;
        this.access = access;
        this.audit = audit;
    }

    /**
     * The file for the flats that match the filters of the flat list (no paging).
     *
     * @throws com.hsp.common.error.HspException as {@link ExportGate#guard}
     */
    public byte[] export(CurrentUser caller, String search, UUID wingId, String type, String use, String occupancy) {
        return gate.guard(caller, ExportKind.FLATS, () -> make(caller, search, wingId, type, use, occupancy));
    }

    private byte[] make(CurrentUser caller, String search, UUID wingId, String type, String use, String occupancy) {
        List<Flat> flats = query.all(caller, search, wingId, type, use, occupancy);
        boolean fullNumbers = caller.can(Permission.PEOPLE_VIEW_MOBILE);
        List<List<Object>> flatRows = new ArrayList<>();
        for (Flat f : flats) {
            flatRows.add(java.util.Arrays.<Object>asList(f.getWing().getCode(), f.getWing().getName(), f.getNumber(), (int) f.getFloor(), FlatSheets.label(f.getType()),
                    FlatSheets.label(f.getUse()), f.getArea(), f.getShareCertificateNo(), f.isOwnerLivesHere() ? "Y" : "N"));
        }
        Map<UUID, List<FlatLink>> byFlat = new HashMap<>();
        List<UUID> ids = flats.stream().map(Flat::getId).toList();
        for (int from = 0; from < ids.size(); from += 500) {
            links.findCurrentOfFlats(ids.subList(from, Math.min(ids.size(), from + 500)))
                    .forEach(l -> byFlat.computeIfAbsent(l.getFlat().getId(), k -> new ArrayList<>()).add(l));
        }
        Set<UUID> memberIds = new HashSet<>();
        byFlat.values().forEach(list -> list.forEach(l -> memberIds.add(l.getMemberId())));
        Map<UUID, MemberSummary> people = summaries(memberIds, fullNumbers);
        List<List<Object>> residentRows = new ArrayList<>();
        for (Flat f : flats) {
            List<FlatLink> list = new ArrayList<>(byFlat.getOrDefault(f.getId(), List.of()));
            list.sort(Comparator.comparing((FlatLink l) -> l.getHousehold()).thenComparing(l -> l.getRelation() == LinkRelation.FAMILY ? 1 : 0)
                    .thenComparing(l -> !l.isPrimary()).thenComparing(l -> l.getMovedInOn() == null ? java.time.LocalDate.MIN : l.getMovedInOn()));
            for (FlatLink l : list) {
                MemberSummary p = people.get(l.getMemberId());
                Tenancy t = l.getRelation() == LinkRelation.TENANT ? l.getTenancy() : null;
                residentRows.add(java.util.Arrays.<Object>asList(f.getWing().getCode(), f.getNumber(), FlatSheets.RowRelation.of(l.getRelation(), l.getHousehold()).label,
                        FlatSheets.label(l.getFamilyRelation()), p == null ? null : p.name(), p == null ? null : (fullNumbers ? p.mobile() : p.maskedMobile()), null,
                        l.isPrimary() ? "Y" : "N", l.getMovedInOn(), t == null ? null : t.getAgreementStart(), t == null ? null : t.getAgreementEnd(),
                        t == null ? null : FlatSheets.label(t.getPoliceVerification())));
            }
        }
        byte[] file = write(flatRows, residentRows);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("flats", flatRows.size());
        detail.put("residents", residentRows.size());
        detail.put("fullNumbers", fullNumbers);
        audit.record(AuditAction.EXPORT, caller.societyId(), new AuditLog.Target("flat_export", null), detail);
        return file;
    }

    private Map<UUID, MemberSummary> summaries(java.util.Collection<UUID> memberIds, boolean full) {
        return memberIds.isEmpty() ? Map.of() : access.summaries(memberIds, full);
    }

    private static byte[] write(List<List<Object>> flatRows, List<List<Object>> residentRows) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            SpreadsheetWriter.write(out, List.of(
                    new SpreadsheetWriter.Sheet(FlatSheets.FLATS, FlatSheets.FLAT_HEADERS, flatRows, false, List.of(14, 20, 12, 8, 14, 14, 14, 24, 28)),
                    new SpreadsheetWriter.Sheet(FlatSheets.RESIDENTS, FlatSheets.RESIDENT_HEADERS, residentRows, false,
                            List.of(14, 12, 18, 16, 24, 16, 26, 14, 14, 16, 16, 18)),
                    FlatImportService.marker()));
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
