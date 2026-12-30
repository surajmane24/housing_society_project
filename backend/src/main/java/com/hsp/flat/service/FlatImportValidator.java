package com.hsp.flat.service;

import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.spreadsheet.CellValue;
import com.hsp.common.spreadsheet.RowData;
import com.hsp.common.spreadsheet.SpreadsheetReader;
import com.hsp.common.text.TextRules;
import com.hsp.common.time.BusinessTime;
import com.hsp.flat.dto.RowMessage;
import com.hsp.flat.entity.FamilyRelation;
import com.hsp.flat.entity.Flat;
import com.hsp.flat.entity.FlatLink;
import com.hsp.flat.entity.FlatType;
import com.hsp.flat.entity.FlatUse;
import com.hsp.flat.entity.Household;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.entity.PoliceVerification;
import com.hsp.flat.entity.Tenancy;
import com.hsp.flat.entity.Wing;
import com.hsp.flat.repository.FlatLinkRepository;
import com.hsp.flat.repository.FlatRepository;
import com.hsp.flat.repository.TenancyRepository;
import com.hsp.flat.repository.WingRepository;
import com.hsp.flat.service.FlatImportPlan.Link;
import com.hsp.flat.service.FlatImportPlan.NewFlat;
import com.hsp.flat.service.FlatImportPlan.NewTenancy;
import com.hsp.flat.service.FlatImportPlan.NewWing;
import com.hsp.flat.service.FlatSheets.RowRelation;
import com.hsp.people.service.LoginAddresses;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.people.service.ResidentAccessService.KnownNumber;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Checks an import file against the rules of design 5.5 step 3 and against the data as it is now, in memory, writing nothing
 * (ADR-010). Every cell is checked on its own first (format, length, BR-15 text rules, formulas); then rows against each other
 * (same flat twice, same number with two names) and against the society (existing flats, people, households, family limit).
 * Messages are translation keys with short parameters; a cell value is never repeated in full (at most 50 characters).
 */
@Component
public class FlatImportValidator {

    public static final int MAX_MESSAGES = 500;
    private static final int SHOW = 50;
    /** The sheet with the flats first, then by row; what one row has keeps its order. */
    private static final Comparator<RowMessage> FILE_ORDER = Comparator.comparing((RowMessage m) -> !FlatSheets.FLATS.equals(m.sheet())).thenComparingInt(RowMessage::row);
    private static final Pattern WING_CODE = Pattern.compile("[A-Za-z0-9]{1,10}");
    private static final Pattern FLAT_NUMBER = Pattern.compile("[A-Za-z0-9][A-Za-z0-9/-]{0,9}");
    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd-MM-uuuu", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);

    private final WingRepository wings;
    private final FlatRepository flats;
    private final FlatLinkRepository links;
    private final TenancyRepository tenancies;
    private final ResidentAccessService access;
    private final LoginAddresses addresses;
    private final Clock clock;
    private final int maxFamily;

    public FlatImportValidator(WingRepository wings, FlatRepository flats, FlatLinkRepository links, TenancyRepository tenancies,
            ResidentAccessService access, LoginAddresses addresses, Clock clock, @Value("${hsp.flat.max-family-per-household:20}") int maxFamily) {
        this.wings = wings;
        this.flats = flats;
        this.links = links;
        this.tenancies = tenancies;
        this.access = access;
        this.addresses = addresses;
        this.clock = clock;
        this.maxFamily = Math.max(1, Math.min(50, maxFamily));
    }

    /** Checks the rows of both sheets. Needs a database session of the society (the caller is in a transaction). */
    public FlatImportPlan validate(SpreadsheetReader.Result file) {
        return new Run(file).run();
    }

    /** A resident row that read well; the cross-row checks may still refuse it. */
    private static final class Cand {
        final RowData row;
        final String flatKey;
        final RowRelation kind;
        final FamilyRelation family;
        final MobileNumber mobile;
        final String name;
        /** Null for a person who is in the society already. */
        final EmailAddress email;
        final Boolean primary;
        final LocalDate movedIn;
        final LocalDate agStart;
        final LocalDate agEnd;
        final PoliceVerification police;
        UUID existingMemberId;
        boolean bad;
        boolean skip;

        Cand(RowData row, String flatKey, RowRelation kind, FamilyRelation family, MobileNumber mobile, String name, EmailAddress email, Boolean primary,
                LocalDate movedIn, LocalDate agStart, LocalDate agEnd, PoliceVerification police) {
            this.row = row;
            this.flatKey = flatKey;
            this.kind = kind;
            this.family = family;
            this.mobile = mobile;
            this.name = name;
            this.email = email;
            this.primary = primary;
            this.movedIn = movedIn;
            this.agStart = agStart;
            this.agEnd = agEnd;
            this.police = police;
        }
    }

    private final class Run {
        final SpreadsheetReader.Result file;
        final FlatImportPlan plan = new FlatImportPlan();
        final LocalDate today = BusinessTime.today(clock);
        final Map<String, Wing> wingsByKey = new HashMap<>();
        final Map<String, Flat> flatsByKey = new HashMap<>();
        final Set<String> fileFlatKeys = new HashSet<>();

        Run(SpreadsheetReader.Result file) {
            this.file = file;
        }

        FlatImportPlan run() {
            plan.ignoredSheets = file.ignoredSheets();
            for (Wing w : wings.findAll()) {
                wingsByKey.put(lower(w.getCode()), w);
            }
            for (Flat f : flats.findAllWithWing()) {
                flatsByKey.put(lower(f.getWing().getCode()) + "|" + lower(f.getNumber()), f);
            }
            flatRows(file.sheets().getOrDefault(FlatSheets.FLATS, List.of()));
            residentRows(file.sheets().getOrDefault(FlatSheets.RESIDENTS, List.of()));
            // B-022: the checks find them one kind after the other; people read them in the order of the file
            plan.errors.sort(FILE_ORDER);
            plan.warnings.sort(FILE_ORDER);
            return plan;
        }

        // ------------------------------------------------------------------------------------------------------ messages

        void message(boolean error, String sheet, int row, int col, String key, String... params) {
            List<String> headers = FlatSheets.FLATS.equals(sheet) ? FlatSheets.FLAT_HEADERS : FlatSheets.RESIDENT_HEADERS;
            Map<String, String> map = new LinkedHashMap<>();
            for (int i = 0; i + 1 < params.length; i += 2) {
                map.put(params[i], params[i + 1]);
            }
            RowMessage m = new RowMessage(sheet, row, col < 0 ? "" : headers.get(col), (error ? "import.errors." : "import.warnings.") + key, map);
            if (error) {
                plan.errorCount++;
                plan.errors.add(m); // all of them: the error file needs every row; the preview shows the first MAX_MESSAGES
            } else {
                plan.warningCount++;
                plan.warnings.add(m);
            }
        }

        // ------------------------------------------------------------------------------------------------------ one row

        /** The cells of one row with the checks every column needs; only the first problem of a cell is reported. */
        final class Cells {
            final String sheet;
            final RowData row;
            boolean ok = true;
            final Set<Integer> reported = new HashSet<>();

            Cells(String sheet, RowData row) {
                this.sheet = sheet;
                this.row = row;
            }

            void error(int col, String key, String... params) {
                ok = false;
                if (reported.add(col)) {
                    message(true, sheet, row.rowNumber(), col, key, params);
                }
            }

            /** The trimmed text, or null when the cell is empty. A formula cell is an error (AC-11.7). */
            String text(int col) {
                CellValue cell = row.cell(col);
                if (cell.formula()) {
                    error(col, "formula");
                    return null;
                }
                String t = cell.text();
                if (t == null) {
                    return null;
                }
                t = t.strip();
                return t.isEmpty() ? null : t;
            }

            String required(int col) {
                String t = text(col);
                if (t == null && !reported.contains(col)) {
                    error(col, "required");
                }
                return t;
            }

            /** A name, wing name or label: BR-15 (no control or format characters, starts with a letter or digit) and the length. */
            String safe(int col, boolean required, int max) {
                return safe(col, required, max, true);
            }

            /** {@code letterFirst} false: the rule of the API for a free-text field (only {@code @SafeText}), e.g. a share certificate number. */
            String safe(int col, boolean required, int max, boolean letterFirst) {
                String t = required ? required(col) : text(col);
                if (t == null) {
                    return null;
                }
                if (t.length() > max) {
                    error(col, "tooLong", "max", String.valueOf(max));
                    return null;
                }
                if (!TextRules.isSafe(t) || (letterFirst && !TextRules.startsWithLetterOrDigit(t))) {
                    error(col, "invalidText", "value", shorten(t));
                    return null;
                }
                return t;
            }

            boolean yesNo(int col, boolean defaultValue) {
                String t = text(col);
                if (t == null) {
                    return defaultValue;
                }
                Optional<Boolean> v = FlatSheets.yesNo(t);
                if (v.isEmpty()) {
                    error(col, "yesNo", "value", shorten(t));
                    return defaultValue;
                }
                return v.get();
            }

            /** A date typed as a real date or as DD-MM-YYYY (strictly). */
            LocalDate date(int col, boolean required) {
                CellValue cell = row.cell(col);
                if (cell.formula()) {
                    error(col, "formula");
                    return null;
                }
                LocalDate d = cell.date();
                if (d == null) {
                    String t = text(col);
                    if (t == null) {
                        if (required) {
                            error(col, "required");
                        }
                        return null;
                    }
                    try {
                        d = LocalDate.parse(t, DMY);
                    } catch (DateTimeParseException e) {
                        error(col, "date", "value", shorten(t));
                        return null;
                    }
                }
                if (d.isBefore(LinkCommandService.EARLIEST)) {
                    error(col, "dateOld");
                    return null;
                }
                return d;
            }

            LocalDate pastDate(int col, boolean required) {
                LocalDate d = date(col, required);
                if (d != null && d.isAfter(today)) {
                    error(col, "dateFuture");
                    return null;
                }
                return d;
            }

            <E> E choice(int col, boolean required, Function<String, Optional<E>> parse, String key) {
                String t = required ? required(col) : text(col);
                if (t == null) {
                    return null;
                }
                Optional<E> v = parse.apply(t);
                if (v.isEmpty()) {
                    error(col, key, "value", shorten(t));
                    return null;
                }
                return v.get();
            }
        }

        // ------------------------------------------------------------------------------------------------------ Flats sheet

        record Parsed(RowData row, String wingCode, String wingName, String number, NewFlat flat) {}

        void flatRows(List<RowData> rows) {
            List<Parsed> parsed = new ArrayList<>();
            Map<String, List<RowData>> byKey = new LinkedHashMap<>();
            for (RowData row : rows) {
                if (isExample(row)) {
                    continue;
                }
                Cells c = new Cells(FlatSheets.FLATS, row);
                String wingCode = c.required(FlatSheets.F_WING);
                if (wingCode != null && !WING_CODE.matcher(wingCode).matches()) {
                    c.error(FlatSheets.F_WING, "wingCode", "value", shorten(wingCode));
                    wingCode = null;
                }
                String wingName = c.safe(FlatSheets.F_WING_NAME, false, 50);
                String number = c.required(FlatSheets.F_NUMBER);
                if (number != null && (!FLAT_NUMBER.matcher(number).matches() || !TextRules.isSafe(number))) {
                    c.error(FlatSheets.F_NUMBER, "flatNumber", "value", shorten(number));
                    number = null;
                }
                Integer floor = floor(c);
                FlatType type = c.choice(FlatSheets.F_TYPE, true, FlatSheets::type, "type");
                FlatUse use = c.choice(FlatSheets.F_USE, false, FlatSheets::use, "use");
                if (use == null && type != null && c.text(FlatSheets.F_USE) == null) {
                    use = type.defaultUse();
                }
                BigDecimal area = area(c);
                String share = c.safe(FlatSheets.F_SHARE, false, 30, false);
                boolean lives = c.yesNo(FlatSheets.F_LIVES, true);
                if (wingCode != null && number != null) {
                    fileFlatKeys.add(lower(wingCode) + "|" + lower(number)); // a flat whose row has another error is still a known flat: no follow-up errors on its residents
                    byKey.computeIfAbsent(lower(wingCode) + "|" + lower(number), k -> new ArrayList<>()).add(row);
                }
                if (c.ok) {
                    parsed.add(new Parsed(row, wingCode, wingName, number,
                            new NewFlat(lower(wingCode), number, floor.shortValue(), type, use, area, share, lives)));
                }
            }
            // AC-11.8: the same flat on two rows: both rows are errors
            Set<Integer> duplicates = new HashSet<>();
            byKey.values().stream().filter(l -> l.size() > 1).forEach(l -> l.forEach(r -> {
                duplicates.add(r.rowNumber());
                message(true, FlatSheets.FLATS, r.rowNumber(), FlatSheets.F_NUMBER, "duplicateFlat", "rows", rowList(l));
            }));
            Map<String, String> newWingNames = new HashMap<>();
            for (Parsed p : parsed) {
                String wingKey = lower(p.wingCode());
                String key = wingKey + "|" + lower(p.number());
                fileFlatKeys.add(key);
                if (duplicates.contains(p.row().rowNumber())) {
                    continue;
                }
                Wing existingWing = wingsByKey.get(wingKey);
                if (existingWing != null) {
                    String has = existingWing.getName() == null ? "" : existingWing.getName();
                    if (p.wingName() != null && !p.wingName().equalsIgnoreCase(has)) {
                        message(false, FlatSheets.FLATS, p.row().rowNumber(), FlatSheets.F_WING_NAME, "wingNameIgnored", "name", shorten(has));
                    }
                } else {
                    String seen = newWingNames.get(wingKey);
                    if (p.wingName() != null && seen != null && !seen.equalsIgnoreCase(p.wingName())) {
                        message(true, FlatSheets.FLATS, p.row().rowNumber(), FlatSheets.F_WING_NAME, "wingNameConflict", "name", shorten(seen));
                        continue;
                    }
                    if (!plan.wings.containsKey(wingKey)) {
                        plan.wings.put(wingKey, new NewWing(p.wingCode(), p.wingName()));
                        newWingNames.put(wingKey, p.wingName());
                    } else if (seen == null && p.wingName() != null) {
                        plan.wings.put(wingKey, new NewWing(plan.wings.get(wingKey).code(), p.wingName()));
                        newWingNames.put(wingKey, p.wingName());
                    }
                }
                Flat existing = flatsByKey.get(key);
                if (existing == null) {
                    plan.flats.add(p.flat());
                } else if (same(existing, p.flat())) {
                    plan.unchangedFlats++;
                } else {
                    message(true, FlatSheets.FLATS, p.row().rowNumber(), FlatSheets.F_NUMBER, "flatDiffers");
                }
            }
        }

        boolean same(Flat f, NewFlat n) {
            return f.getFloor() == n.floor() && f.getType() == n.type() && f.getUse() == n.use() && f.getArea().compareTo(n.area()) == 0
                    && Objects.equals(f.getShareCertificateNo(), n.shareCertificateNo()) && f.isOwnerLivesHere() == n.ownerLivesHere();
        }

        Integer floor(Cells c) {
            String t = c.required(FlatSheets.F_FLOOR);
            if (t == null) {
                return null;
            }
            try {
                int v = Integer.parseInt(t);
                if (v < -3 || v > 200) {
                    c.error(FlatSheets.F_FLOOR, "floor", "value", shorten(t));
                    return null;
                }
                return v;
            } catch (NumberFormatException e) {
                c.error(FlatSheets.F_FLOOR, "floor", "value", shorten(t));
                return null;
            }
        }

        BigDecimal area(Cells c) {
            String t = c.required(FlatSheets.F_AREA);
            if (t == null) {
                return null;
            }
            try {
                BigDecimal v = new BigDecimal(t.replace(",", "")).stripTrailingZeros();
                if (v.signum() <= 0 || v.scale() > 2 || v.precision() - v.scale() > 5) {
                    c.error(FlatSheets.F_AREA, "area", "value", shorten(t));
                    return null;
                }
                return v.setScale(2, RoundingMode.UNNECESSARY);
            } catch (NumberFormatException e) {
                c.error(FlatSheets.F_AREA, "area", "value", shorten(t));
                return null;
            }
        }

        // ------------------------------------------------------------------------------------------------------ Residents sheet

        void residentRows(List<RowData> rows) {
            List<Cand> cands = new ArrayList<>();
            // who is in HSP already: only a new person needs an address (F-025 AC-6.4)
            Map<String, KnownNumber> known = access.knownNumbers(numbersOf(rows));
            for (RowData row : rows) {
                if (isExample(row)) {
                    continue;
                }
                Cells c = new Cells(FlatSheets.RESIDENTS, row);
                String wingCode = c.required(FlatSheets.R_WING);
                String number = c.required(FlatSheets.R_FLAT);
                RowRelation kind = c.choice(FlatSheets.R_RELATION, true, FlatSheets::relation, "relation");
                FamilyRelation family = c.choice(FlatSheets.R_FAMILY, false, FlatSheets::familyRelation, "familyRelation");
                if (kind != null && kind.relation == LinkRelation.FAMILY && family == null && c.text(FlatSheets.R_FAMILY) == null) {
                    c.error(FlatSheets.R_FAMILY, "required");
                }
                String name = c.safe(FlatSheets.R_NAME, true, 100);
                if (name != null && name.length() < 2) {
                    c.error(FlatSheets.R_NAME, "tooShort");
                    name = null;
                }
                MobileNumber mobile = null;
                String mobileText = c.required(FlatSheets.R_MOBILE);
                if (mobileText != null) {
                    mobile = MobileNumber.parse(mobileText).orElse(null);
                    if (mobile == null) {
                        c.error(FlatSheets.R_MOBILE, "mobile", "value", shorten(mobileText));
                    }
                }
                EmailAddress email = known.containsKey(mobile == null ? "" : mobile.e164()) ? null : newAddress(c, mobile != null);
                boolean primary = c.yesNo(FlatSheets.R_PRIMARY, false);
                boolean needsDate = kind != null && kind.relation != LinkRelation.FAMILY;
                LocalDate movedIn = c.pastDate(FlatSheets.R_MOVED_IN, needsDate);
                LocalDate agStart = c.date(FlatSheets.R_AG_START, false);
                LocalDate agEnd = c.date(FlatSheets.R_AG_END, false);
                PoliceVerification police = c.choice(FlatSheets.R_POLICE, false, FlatSheets::police, "police");
                String key = null;
                if (wingCode != null && number != null) {
                    key = lower(wingCode) + "|" + lower(number);
                    if (!fileFlatKeys.contains(key) && !flatsByKey.containsKey(key)) {
                        c.error(FlatSheets.R_FLAT, "flatNotFound", "wing", shorten(wingCode), "flat", shorten(number));
                    }
                }
                if (c.ok) {
                    cands.add(new Cand(row, key, kind, family, mobile, name, email, primary, movedIn, agStart, agEnd, police));
                }
            }
            crossChecks(cands, known);
        }

        Set<String> numbersOf(List<RowData> rows) {
            return rows.stream().filter(r -> !isExample(r)).map(r -> MobileNumber.parse(r.cell(FlatSheets.R_MOBILE).text())).flatMap(Optional::stream)
                    .map(MobileNumber::e164).collect(Collectors.toCollection(LinkedHashSet::new));
        }

        /** The address of a new person: required, one address of the usual format. A wrong number is reported first, then an empty cell is no second error. */
        EmailAddress newAddress(Cells c, boolean required) {
            String text = c.text(FlatSheets.R_EMAIL);
            if (text == null) {
                if (required && !c.reported.contains(FlatSheets.R_EMAIL)) {
                    c.error(FlatSheets.R_EMAIL, "emailRequired");
                }
                return null;
            }
            Optional<EmailAddress> address = EmailAddress.parse(text);
            if (address.isEmpty()) {
                c.error(FlatSheets.R_EMAIL, "email", "value", shorten(text));
            }
            return address.orElse(null);
        }

        void crossChecks(List<Cand> cands, Map<String, KnownNumber> known) {
            // AC-11.8: the same number with two different names
            Map<String, List<Cand>> byMobile = new LinkedHashMap<>();
            cands.forEach(c -> byMobile.computeIfAbsent(c.mobile.e164(), k -> new ArrayList<>()).add(c));
            byMobile.values().forEach(group -> {
                if (group.stream().map(c -> lower(c.name)).distinct().count() > 1) {
                    String rows = rowList(group.stream().map(g -> g.row).toList());
                    group.forEach(c -> fail(c, FlatSheets.R_MOBILE, "duplicateMobile", "rows", rows));
                }
            });
            for (Cand c : cands) {
                if (c.bad) {
                    continue;
                }
                KnownNumber k = known.get(c.mobile.e164());
                if (k == null) {
                    continue;
                }
                if (k.memberId() == null) {
                    fail(c, FlatSheets.R_MOBILE, "mobileNotAvailable"); // the neutral text of F-002 E-4: no word about the other society
                } else if ("DEACTIVATED".equals(k.status())) {
                    fail(c, FlatSheets.R_MOBILE, "deactivated");
                } else {
                    c.existingMemberId = k.memberId();
                    if (!lower(k.name()).equals(lower(c.name))) {
                        message(false, FlatSheets.RESIDENTS, c.row.rowNumber(), FlatSheets.R_NAME, "nameDiffers", "name", shorten(k.name()));
                    }
                }
            }
            addressRules(cands);
            plan.existingPeopleRows = (int) cands.stream().filter(c -> !c.bad && c.existingMemberId != null).count();
            // per flat
            Map<String, List<Cand>> byFlat = new LinkedHashMap<>();
            cands.stream().filter(c -> !c.bad).forEach(c -> byFlat.computeIfAbsent(c.flatKey, k -> new ArrayList<>()).add(c));
            Map<UUID, List<FlatLink>> existingLinks = new HashMap<>();
            Map<UUID, Tenancy> existingTenancy = new HashMap<>();
            List<UUID> ids = byFlat.keySet().stream().map(flatsByKey::get).filter(Objects::nonNull).map(Flat::getId).toList();
            for (int from = 0; from < ids.size(); from += 500) {
                List<UUID> chunk = ids.subList(from, Math.min(ids.size(), from + 500));
                links.findCurrentOfFlats(chunk).forEach(l -> existingLinks.computeIfAbsent(l.getFlat().getId(), k -> new ArrayList<>()).add(l));
                tenancies.findCurrentOf(chunk).forEach(t -> existingTenancy.put(t.getFlat().getId(), t));
            }
            List<Link> planned = new ArrayList<>();
            for (Map.Entry<String, List<Cand>> entry : byFlat.entrySet()) {
                Flat existing = flatsByKey.get(entry.getKey());
                List<FlatLink> current = existing == null ? List.of() : existingLinks.getOrDefault(existing.getId(), List.of());
                Tenancy tenancy = existing == null ? null : existingTenancy.get(existing.getId());
                flatGroup(entry.getKey(), entry.getValue(), current, tenancy, planned);
            }
            // owners and tenants first, family after (the sort is stable)
            planned.sort(Comparator.comparingInt(l -> l.kind().relation == LinkRelation.FAMILY ? 1 : 0));
            plan.links.addAll(planned);
        }

        /**
         * F-025 AC-11.6: the sharing rules for the new people of the file, together with the people of the society and with each other. A new person on
         * several rows (two flats) counts once and has one address. Every new person here is a resident, so only the society can hold a committee role.
         */
        void addressRules(List<Cand> cands) {
            Map<String, List<Cand>> byMobile = new LinkedHashMap<>();
            cands.stream().filter(c -> !c.bad && c.existingMemberId == null).forEach(c -> byMobile.computeIfAbsent(c.mobile.e164(), k -> new ArrayList<>()).add(c));
            byMobile.values().stream().filter(rows -> rows.stream().map(c -> c.email).distinct().count() > 1).forEach(rows -> {
                String numbers = rowList(rows.stream().map(c -> c.row).toList());
                rows.forEach(c -> fail(c, FlatSheets.R_EMAIL, "emailConflict", "rows", numbers));
            });
            Map<String, List<Cand>> byAddress = new LinkedHashMap<>();
            byMobile.values().stream().flatMap(List::stream).filter(c -> !c.bad)
                    .forEach(c -> byAddress.computeIfAbsent(c.email.normalised(), k -> new ArrayList<>()).add(c));
            Map<String, LoginAddresses.Use> uses = addresses.uses(byAddress.keySet());
            byAddress.forEach((address, rows) -> {
                int people = (int) rows.stream().map(c -> c.mobile.e164()).distinct().count();
                addresses.refusal(uses.getOrDefault(address, LoginAddresses.Use.NONE), people, false).ifPresent(code -> {
                    if (code == ErrorCode.EMAIL_SHARE_LIMIT) {
                        String max = String.valueOf(addresses.maxPeople());
                        rows.forEach(c -> fail(c, FlatSheets.R_EMAIL, "emailShareLimit", "max", max));
                    } else {
                        rows.forEach(c -> fail(c, FlatSheets.R_EMAIL, "emailCommitteeShared"));
                    }
                });
            });
        }

        void flatGroup(String flatKey, List<Cand> group, List<FlatLink> current, Tenancy tenancy, List<Link> planned) {
            // the same person twice in one flat
            Map<String, List<Cand>> byMobile = new LinkedHashMap<>();
            group.forEach(c -> byMobile.computeIfAbsent(c.mobile.e164(), k -> new ArrayList<>()).add(c));
            byMobile.values().stream().filter(l -> l.size() > 1).forEach(l -> l.forEach(c -> fail(c, FlatSheets.R_MOBILE, "samePersonTwice")));
            // somebody who lives in the flat already: the same link is "unchanged", another one is an error
            for (Cand c : group) {
                if (c.bad || c.existingMemberId == null) {
                    continue;
                }
                for (FlatLink l : current) {
                    if (l.getMemberId().equals(c.existingMemberId) && !c.skip && !c.bad) {
                        if (l.getRelation() == c.kind.relation && l.getHousehold() == c.kind.household) {
                            c.skip = true;
                            plan.unchangedLinks++;
                            message(false, FlatSheets.RESIDENTS, c.row.rowNumber(), FlatSheets.R_MOBILE, "alreadyLinked");
                        } else {
                            fail(c, FlatSheets.R_MOBILE, "otherLink");
                        }
                    }
                }
            }
            List<Cand> live = group.stream().filter(c -> !c.bad && !c.skip).toList();
            List<Cand> owners = of(live, RowRelation.OWNER);
            List<Cand> tenants = of(live, RowRelation.TENANT);
            List<Cand> famOwner = of(live, RowRelation.FAMILY_OF_OWNER);
            List<Cand> famTenant = of(live, RowRelation.FAMILY_OF_TENANT);
            boolean hasOwner = !owners.isEmpty() || current.stream().anyMatch(l -> l.getRelation() == LinkRelation.OWNER);
            boolean hasTenancy = !tenants.isEmpty() || tenancy != null;
            if (!tenants.isEmpty() && tenancy != null) {
                tenants.forEach(c -> fail(c, FlatSheets.R_RELATION, "tenancyExists"));
                tenants = List.of();
            }
            if (!hasOwner) {
                famOwner.forEach(c -> fail(c, FlatSheets.R_RELATION, "noOwner"));
            }
            if (!hasTenancy) {
                famTenant.forEach(c -> fail(c, FlatSheets.R_RELATION, "noTenant"));
            }
            famOwner.stream().filter(c -> Boolean.TRUE.equals(c.primary)).forEach(c -> fail(c, FlatSheets.R_PRIMARY, "familyPrimary"));
            famTenant.stream().filter(c -> Boolean.TRUE.equals(c.primary)).forEach(c -> fail(c, FlatSheets.R_PRIMARY, "familyPrimary"));
            boolean ownerHasPrimary = current.stream().anyMatch(l -> l.getHousehold() == Household.OWNER && l.isPrimary());
            boolean tenantHasPrimary = current.stream().anyMatch(l -> l.getHousehold() == Household.TENANT && l.isPrimary());
            Cand ownerPrimary = primary(owners, ownerHasPrimary);
            Cand tenantPrimary = primary(tenants, tenantHasPrimary);
            famLimit(famOwner, current, Household.OWNER);
            famLimit(famTenant, current, Household.TENANT);
            if (!tenants.isEmpty()) {
                tenancyOf(flatKey, tenants);
            }
            for (Cand c : live) {
                if (c.bad) {
                    continue;
                }
                boolean primary = c == ownerPrimary || c == tenantPrimary;
                LocalDate movedIn = c.movedIn == null ? today : c.movedIn;
                planned.add(new Link(c.row.rowNumber(), flatKey, c.kind, c.family, c.mobile, c.name, c.email, primary, movedIn, c.existingMemberId));
            }
        }

        /** One primary person per household: exactly one row says Y, or none says it and the first row is it; never when there is one already. */
        Cand primary(List<Cand> rows, boolean householdHasPrimary) {
            List<Cand> live = rows.stream().filter(c -> !c.bad).toList();
            List<Cand> yes = live.stream().filter(c -> Boolean.TRUE.equals(c.primary)).toList();
            if (householdHasPrimary) {
                yes.forEach(c -> fail(c, FlatSheets.R_PRIMARY, "primaryExists"));
                return null;
            }
            if (yes.size() > 1) {
                yes.forEach(c -> fail(c, FlatSheets.R_PRIMARY, "primaryTwice"));
                return null;
            }
            if (yes.size() == 1) {
                return yes.get(0);
            }
            return live.isEmpty() ? null : live.get(0);
        }

        void famLimit(List<Cand> family, List<FlatLink> current, Household household) {
            long existing = current.stream().filter(l -> l.getHousehold() == household && l.getRelation() == LinkRelation.FAMILY).count();
            List<Cand> live = family.stream().filter(c -> !c.bad).toList();
            if (!live.isEmpty() && existing + live.size() > maxFamily) {
                live.forEach(c -> fail(c, FlatSheets.R_RELATION, "familyLimit", "limit", String.valueOf(maxFamily)));
            }
        }

        /** The tenant rows of one flat form one new tenancy with one set of agreement data. */
        void tenancyOf(String flatKey, List<Cand> tenants) {
            List<Cand> live = tenants.stream().filter(c -> !c.bad).toList();
            if (live.isEmpty()) {
                return;
            }
            LocalDate start = null;
            LocalDate end = null;
            PoliceVerification police = null;
            boolean conflict = false;
            for (Cand c : live) {
                if (c.agStart != null) {
                    conflict |= start != null && !start.equals(c.agStart);
                    start = start == null ? c.agStart : start;
                }
                if (c.agEnd != null) {
                    conflict |= end != null && !end.equals(c.agEnd);
                    end = end == null ? c.agEnd : end;
                }
                if (c.police != null) {
                    conflict |= police != null && police != c.police;
                    police = police == null ? c.police : police;
                }
            }
            if (conflict) {
                live.forEach(c -> fail(c, FlatSheets.R_AG_START, "agreementConflict"));
                return;
            }
            if (start != null && end != null && !end.isAfter(start)) {
                live.forEach(c -> fail(c, FlatSheets.R_AG_END, "dateOrder"));
                return;
            }
            LocalDate movedIn = live.stream().map(c -> c.movedIn).min(LocalDate::compareTo).orElse(today);
            plan.tenancies.add(new NewTenancy(flatKey, movedIn, start, end, police == null ? PoliceVerification.NOT_RECORDED : police));
        }

        List<Cand> of(List<Cand> live, RowRelation kind) {
            return new ArrayList<>(live.stream().filter(c -> c.kind == kind && !c.bad).toList());
        }

        void fail(Cand c, int col, String key, String... params) {
            if (!c.bad) {
                c.bad = true;
                message(true, FlatSheets.RESIDENTS, c.row.rowNumber(), col, key, params);
            }
        }
    }

    private static boolean isExample(RowData row) {
        String first = row.cell(0).text();
        return first != null && first.strip().equalsIgnoreCase(FlatSheets.EXAMPLE);
    }

    private static String lower(String text) {
        return text == null ? "" : text.strip().toLowerCase(Locale.ROOT);
    }

    /** Never more than 50 characters of a cell in a message, and no control characters (the text goes to a screen and a file). */
    static String shorten(String text) {
        String safe = TextRules.replaceUnsafe(text);
        return safe.length() <= SHOW ? safe : safe.substring(0, SHOW) + "…";
    }

    private static String rowList(List<RowData> rows) {
        LinkedHashSet<Integer> numbers = new LinkedHashSet<>();
        rows.forEach(r -> numbers.add(r.rowNumber()));
        return numbers.stream().limit(10).map(String::valueOf).collect(Collectors.joining(", ")) + (numbers.size() > 10 ? ", …" : "");
    }
}
