package com.hsp.flat.entity;

/** The kind of a flat (F-003 Q3). The same names are in {@code FLAT_TYPES} of {@code packages/shared/constants} and in the check of V10. */
public enum FlatType {
    ONE_RK(FlatUse.RESIDENTIAL), ONE_BHK(FlatUse.RESIDENTIAL), TWO_BHK(FlatUse.RESIDENTIAL), THREE_BHK(FlatUse.RESIDENTIAL),
    FOUR_BHK(FlatUse.RESIDENTIAL), FIVE_BHK_PLUS(FlatUse.RESIDENTIAL), PENTHOUSE(FlatUse.RESIDENTIAL), ROW_HOUSE(FlatUse.RESIDENTIAL),
    SHOP(FlatUse.COMMERCIAL), OFFICE(FlatUse.COMMERCIAL), OTHER(FlatUse.RESIDENTIAL);

    private final FlatUse defaultUse;

    FlatType(FlatUse defaultUse) {
        this.defaultUse = defaultUse;
    }

    /** What the form fills in for this type; the admin may change it. The server only checks the value. */
    public FlatUse defaultUse() {
        return defaultUse;
    }
}
