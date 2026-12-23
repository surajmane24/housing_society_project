package com.hsp.common.storage;

/** What {@code attach} changed, for the audit row of the feature. */
public record AttachResult(int added, int removed, int kept) {

    public boolean changed() {
        return added > 0 || removed > 0;
    }
}
