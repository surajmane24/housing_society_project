package com.hsp.common.storage.internal;

/** Why a file was removed: taken away from its owner, never attached in time, thrown away by its uploader, or the storage did not take it. */
public enum RemoveReason {
    DETACHED, EXPIRED, DISCARDED, UPLOAD_FAILED
}
