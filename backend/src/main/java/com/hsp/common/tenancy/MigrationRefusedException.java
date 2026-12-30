package com.hsp.common.tenancy;

/** A check around the migrations refused the database (B-106): before them, so nothing was changed, or after them, so they are applied. */
public class MigrationRefusedException extends StartRefusedException {

    private final String appliedVersion;

    MigrationRefusedException(String appliedVersion, IllegalStateException reason) {
        super(reason.getMessage(), reason);
        this.appliedVersion = appliedVersion;
    }

    /** The version the database is at after the migrations; null when the check came before them. */
    public String appliedVersion() {
        return appliedVersion;
    }
}
