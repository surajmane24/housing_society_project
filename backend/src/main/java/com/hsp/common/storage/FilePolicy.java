package com.hsp.common.storage;

import java.util.Arrays;
import java.util.Set;

/**
 * What a feature accepts (F-007 design 2.2): the kinds and limits of its files. A constant of the feature:
 * <pre>{@code
 * public static final FilePolicy BILLS = FilePolicy.of("EXPENSE_BILL").kinds(FileKind.JPEG, FileKind.PNG, FileKind.PDF)
 *         .maxBytes(5 * 1024 * 1024).maxPerOwner(5).maxPixels(50_000_000).maxSide(2000).maxPendingPerUploader(20).build();
 * }</pre>
 * The hard limits below hold for every policy: files are held in memory, so a larger one needs an amendment of ADR-017.
 *
 * @param purpose               stored on the row and part of the object key; 3 to 30 capital letters or _
 * @param kinds                 the kinds that are accepted
 * @param maxBytes              the most bytes that may be sent, and the most that are stored
 * @param maxPerOwner           the most files of one record
 * @param maxPixels             width times height of a picture as it is sent
 * @param maxSide               a larger picture is stored with this longer side
 * @param maxPendingPerUploader the most files of this purpose one person may have uploaded and not attached
 */
public record FilePolicy(String purpose, Set<FileKind> kinds, int maxBytes, int maxPerOwner, int maxPixels, int maxSide, int maxPendingPerUploader) {

    public static final int HARD_MAX_BYTES = 10 * 1024 * 1024;
    /** The places the table has. A record that uses all of them cannot change the order of its files: that needs one free place. No feature comes near it */
    public static final int HARD_MAX_PER_OWNER = 20;
    public static final int HARD_MAX_PIXELS = 50_000_000;
    public static final int HARD_MAX_SIDE = 4000;

    public FilePolicy {
        if (purpose == null || !OwnerRef.NAME.matcher(purpose).matches()) {
            throw new IllegalArgumentException("A purpose is 3 to 30 capital letters or _");
        }
        if (kinds == null || kinds.isEmpty()) {
            throw new IllegalArgumentException(purpose + ": name at least one kind");
        }
        kinds = Set.copyOf(kinds);
        range(purpose, "maxBytes", maxBytes, HARD_MAX_BYTES);
        range(purpose, "maxPerOwner", maxPerOwner, HARD_MAX_PER_OWNER);
        range(purpose, "maxPixels", maxPixels, HARD_MAX_PIXELS);
        range(purpose, "maxSide", maxSide, HARD_MAX_SIDE);
        range(purpose, "maxPendingPerUploader", maxPendingPerUploader, 100);
    }

    private static void range(String purpose, String name, int value, int max) {
        if (value < 1 || value > max) {
            throw new IllegalArgumentException(purpose + ": " + name + " must be between 1 and " + max);
        }
    }

    public static Builder of(String purpose) {
        return new Builder(purpose);
    }

    /** Starts with the limits of a bill photo, so a feature names only what is different. */
    public static final class Builder {

        private final String purpose;
        private Set<FileKind> kinds = Set.of();
        private int maxBytes = 5 * 1024 * 1024;
        private int maxPerOwner = 5;
        private int maxPixels = HARD_MAX_PIXELS;
        private int maxSide = 2000;
        private int maxPendingPerUploader = 20;

        private Builder(String purpose) {
            this.purpose = purpose;
        }

        public Builder kinds(FileKind... kinds) {
            this.kinds = Set.copyOf(Arrays.asList(kinds));
            return this;
        }

        public Builder maxBytes(int maxBytes) {
            this.maxBytes = maxBytes;
            return this;
        }

        public Builder maxPerOwner(int maxPerOwner) {
            this.maxPerOwner = maxPerOwner;
            return this;
        }

        public Builder maxPixels(int maxPixels) {
            this.maxPixels = maxPixels;
            return this;
        }

        public Builder maxSide(int maxSide) {
            this.maxSide = maxSide;
            return this;
        }

        public Builder maxPendingPerUploader(int maxPendingPerUploader) {
            this.maxPendingPerUploader = maxPendingPerUploader;
            return this;
        }

        public FilePolicy build() {
            return new FilePolicy(purpose, kinds, maxBytes, maxPerOwner, maxPixels, maxSide, maxPendingPerUploader);
        }
    }
}
