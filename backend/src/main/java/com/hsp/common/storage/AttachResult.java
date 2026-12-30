package com.hsp.common.storage;

/**
 * What {@code attach} changed, for the audit row of the feature.
 *
 * @param reordered files that stayed are in another order now (B-069)
 */
public record AttachResult(int added, int removed, int kept, boolean reordered) {

    public AttachResult(int added, int removed, int kept) {
        this(added, removed, kept, false);
    }

    public boolean changed() {
        return added > 0 || removed > 0 || reordered;
    }
}
