package com.hsp.flat.service;

import com.hsp.common.spreadsheet.SheetSpec;
import com.hsp.flat.entity.FamilyRelation;
import com.hsp.flat.entity.FlatType;
import com.hsp.flat.entity.FlatUse;
import com.hsp.flat.entity.Household;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.entity.PoliceVerification;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * The shape of the import and export file (requirements 5.6, ADR-010): sheet names, headers, the version marker and the words of the
 * choice columns. Import and export use the same, so an exported file imports again (AC-12.3). A word is read ignoring case, spaces,
 * dashes and underscores, and the enum name is accepted too ({@code TWO_BHK}).
 */
public final class FlatSheets {

    public static final String MARKER = "HSP-FLATS-1";
    public static final String FLATS = "Flats";
    public static final String RESIDENTS = "Residents";
    public static final String INSTRUCTIONS = "Instructions";
    /** The first cell of a row that is only an example in the template; the importer skips it (no wing code can look like this). */
    public static final String EXAMPLE = "(example)";

    public static final List<String> FLAT_HEADERS = List.of("Wing code", "Wing name", "Flat number", "Floor", "Type", "Use", "Area (sq.ft)",
            "Share certificate number", "Owner household lives here (Y/N)");
    public static final List<String> RESIDENT_HEADERS = List.of("Wing code", "Flat number", "Relation", "Family relation", "Name", "Mobile", "Email",
            "Primary (Y/N)", "Move-in date", "Agreement start", "Agreement end", "Police verification");

    /** Column numbers of the Flats sheet. */
    public static final int F_WING = 0, F_WING_NAME = 1, F_NUMBER = 2, F_FLOOR = 3, F_TYPE = 4, F_USE = 5, F_AREA = 6, F_SHARE = 7, F_LIVES = 8;
    /** Column numbers of the Residents sheet. */
    public static final int R_WING = 0, R_FLAT = 1, R_RELATION = 2, R_FAMILY = 3, R_NAME = 4, R_MOBILE = 5, R_EMAIL = 6, R_PRIMARY = 7, R_MOVED_IN = 8,
            R_AG_START = 9, R_AG_END = 10, R_POLICE = 11;

    /** What a Residents row is: the relation column splits into the link relation and the household. */
    public enum RowRelation {
        OWNER(LinkRelation.OWNER, Household.OWNER, "Owner"),
        TENANT(LinkRelation.TENANT, Household.TENANT, "Tenant"),
        FAMILY_OF_OWNER(LinkRelation.FAMILY, Household.OWNER, "Family of owner"),
        FAMILY_OF_TENANT(LinkRelation.FAMILY, Household.TENANT, "Family of tenant");

        public final LinkRelation relation;
        public final Household household;
        public final String label;

        RowRelation(LinkRelation relation, Household household, String label) {
            this.relation = relation;
            this.household = household;
            this.label = label;
        }

        public static RowRelation of(LinkRelation relation, Household household) {
            for (RowRelation r : values()) {
                if (r.relation == relation && r.household == household) {
                    return r;
                }
            }
            throw new IllegalArgumentException(relation + "/" + household);
        }
    }

    private static final Map<FlatType, String> TYPE_LABELS = Map.ofEntries(Map.entry(FlatType.ONE_RK, "1RK"), Map.entry(FlatType.ONE_BHK, "1BHK"),
            Map.entry(FlatType.TWO_BHK, "2BHK"), Map.entry(FlatType.THREE_BHK, "3BHK"), Map.entry(FlatType.FOUR_BHK, "4BHK"),
            Map.entry(FlatType.FIVE_BHK_PLUS, "5BHK or more"), Map.entry(FlatType.PENTHOUSE, "Penthouse"), Map.entry(FlatType.ROW_HOUSE, "Row house"),
            Map.entry(FlatType.SHOP, "Shop"), Map.entry(FlatType.OFFICE, "Office"), Map.entry(FlatType.OTHER, "Other"));
    private static final Map<FamilyRelation, String> FAMILY_LABELS = Map.of(FamilyRelation.SPOUSE, "Spouse", FamilyRelation.SON, "Son",
            FamilyRelation.DAUGHTER, "Daughter", FamilyRelation.FATHER, "Father", FamilyRelation.MOTHER, "Mother", FamilyRelation.BROTHER, "Brother",
            FamilyRelation.SISTER, "Sister", FamilyRelation.OTHER_RELATIVE, "Other relative");
    private static final Map<PoliceVerification, String> POLICE_LABELS = Map.of(PoliceVerification.NOT_RECORDED, "Not recorded",
            PoliceVerification.PENDING, "Pending", PoliceVerification.DONE, "Done");

    private FlatSheets() {
    }

    public static SheetSpec flatsSpec(int maxRows) {
        return new SheetSpec(FLATS, FLAT_HEADERS, maxRows);
    }

    public static SheetSpec residentsSpec(int maxRows) {
        return new SheetSpec(RESIDENTS, RESIDENT_HEADERS, maxRows);
    }

    public static String label(FlatType type) {
        return TYPE_LABELS.get(type);
    }

    public static String label(FlatUse use) {
        return use == FlatUse.RESIDENTIAL ? "Residential" : "Commercial";
    }

    public static String label(FamilyRelation relation) {
        return relation == null ? null : FAMILY_LABELS.get(relation);
    }

    public static String label(PoliceVerification verification) {
        return verification == null ? null : POLICE_LABELS.get(verification);
    }

    public static Optional<FlatType> type(String text) {
        return parse(FlatType.values(), text, TYPE_LABELS::get);
    }

    public static Optional<FlatUse> use(String text) {
        return parse(FlatUse.values(), text, FlatSheets::label);
    }

    public static Optional<FamilyRelation> familyRelation(String text) {
        return parse(FamilyRelation.values(), text, FAMILY_LABELS::get);
    }

    public static Optional<PoliceVerification> police(String text) {
        return parse(PoliceVerification.values(), text, POLICE_LABELS::get);
    }

    public static Optional<RowRelation> relation(String text) {
        return parse(RowRelation.values(), text, r -> r.label);
    }

    /** Y or N (also Yes, No, True, False); empty when the text is neither. */
    public static Optional<Boolean> yesNo(String text) {
        String n = normal(text);
        if (n.equals("y") || n.equals("yes") || n.equals("true")) {
            return Optional.of(true);
        }
        if (n.equals("n") || n.equals("no") || n.equals("false")) {
            return Optional.of(false);
        }
        return Optional.empty();
    }

    private static <E extends Enum<E>> Optional<E> parse(E[] values, String text, Function<E, String> label) {
        String n = normal(text);
        for (E value : values) {
            if (n.equals(normal(value.name())) || n.equals(normal(label.apply(value)))) {
                return Optional.of(value);
            }
        }
        return Optional.empty();
    }

    private static String normal(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("[\\s_\\-]+", "");
    }
}
