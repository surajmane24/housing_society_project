package com.hsp.common.storage.internal;

import com.hsp.common.storage.FileScanner;
import java.nio.charset.StandardCharsets;

/**
 * Stands in for the scan service on a developer's computer and in the browser tests (B-065, D-31): it knows nothing but the harmless standard test file of virus
 * scanners. {@code StartupSettingsGuard} refuses it in staging and production.
 */
final class EicarStubScanner implements FileScanner {

    /** Put together at run time, so that no scanner takes this class, or the jar, for the test file. */
    private static final String TEST_FILE = new StringBuilder("X5O!P%@AP[4\\PZX54(P^)7CC)7}$").append("EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*").toString();

    @Override
    public Result scan(byte[] content) {
        return new String(content, StandardCharsets.ISO_8859_1).contains(TEST_FILE) ? Result.INFECTED : Result.CLEAN;
    }

    @Override
    public boolean answers() {
        return true;
    }
}
