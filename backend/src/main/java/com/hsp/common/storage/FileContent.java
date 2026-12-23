package com.hsp.common.storage;

/** The checked bytes of a file, ready to be sent as a download ({@code FileResponses}). */
public record FileContent(StoredFileInfo info, byte[] bytes) {

    public String contentType() {
        return info.kind().contentType();
    }

    /** Without the bytes. */
    @Override
    public String toString() {
        return "FileContent[" + info.id() + "]";
    }
}
