package com.hsp.common.storage.internal;

/** The life of a file: {@code PENDING} (uploaded, no owner yet), {@code ATTACHED}, {@code REMOVED} (nobody can read it), {@code PURGED} (the bytes are gone). */
public enum FileStatus {
    PENDING, ATTACHED, REMOVED, PURGED
}
