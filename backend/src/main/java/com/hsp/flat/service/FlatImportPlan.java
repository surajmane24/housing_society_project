package com.hsp.flat.service;

import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MobileNumber;
import com.hsp.flat.dto.ImportCounts;
import com.hsp.flat.dto.RowMessage;
import com.hsp.flat.entity.FamilyRelation;
import com.hsp.flat.entity.FlatType;
import com.hsp.flat.entity.FlatUse;
import com.hsp.flat.entity.PoliceVerification;
import com.hsp.flat.service.FlatSheets.RowRelation;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What a checked import file would do, and what is wrong with it (ADR-010, design 5.5). Made by {@link FlatImportValidator} from the
 * file and the data as it is now; nothing is written. Keys: wing key = wing code in lower case; flat key = wing key, {@code |}, flat
 * number in lower case.
 */
public final class FlatImportPlan {

    public record NewWing(String code, String name) {}

    public record NewFlat(String wingKey, String number, short floor, FlatType type, FlatUse use, BigDecimal area, String shareCertificateNo,
            boolean ownerLivesHere) {}

    /** A link to create; {@code existingMemberId} is null when the person is new (invited by the import) and {@code email} is null when he is not: his stored address never changes. */
    public record Link(int row, String flatKey, RowRelation kind, FamilyRelation familyRelation, MobileNumber mobile, String name, EmailAddress email,
            boolean primary, LocalDate movedIn, UUID existingMemberId) {}

    public record NewTenancy(String flatKey, LocalDate movedIn, LocalDate agreementStart, LocalDate agreementEnd, PoliceVerification police) {}

    final Map<String, NewWing> wings = new LinkedHashMap<>();
    final List<NewFlat> flats = new ArrayList<>();
    final List<Link> links = new ArrayList<>();
    final List<NewTenancy> tenancies = new ArrayList<>();
    final List<RowMessage> errors = new ArrayList<>();
    final List<RowMessage> warnings = new ArrayList<>();
    int errorCount;
    int warningCount;
    int unchangedFlats;
    int unchangedLinks;
    int existingPeopleRows;
    List<String> ignoredSheets = List.of();

    public int errorCount() {
        return errorCount;
    }

    public int warningCount() {
        return warningCount;
    }

    public List<RowMessage> errors() {
        return errors;
    }

    public List<RowMessage> warnings() {
        return warnings;
    }

    public ImportCounts counts() {
        long newPeople = links.stream().filter(l -> l.existingMemberId() == null).map(l -> l.mobile().e164()).distinct().count();
        long toExisting = links.stream().filter(l -> l.existingMemberId() != null).count();
        return new ImportCounts(wings.size(), flats.size(), unchangedFlats, (int) newPeople, (int) toExisting, links.size(), unchangedLinks,
                existingPeopleRows);
    }

    public boolean canImport() {
        return errorCount == 0 && (!wings.isEmpty() || !flats.isEmpty() || !links.isEmpty());
    }
}
