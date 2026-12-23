package com.hsp.common.storage;

/**
 * The kinds of file HSP can keep. The kind is decided by the content of the file (ADR-017 rule 5), never by its name or by what the browser
 * says. A new kind needs a signature check in {@code FileSniffer} and a line in the CHECK of {@code stored_file.kind}.
 */
public enum FileKind {

    JPEG("image/jpeg", "jpg"),
    PNG("image/png", "png"),
    PDF("application/pdf", "pdf");

    private final String contentType;
    private final String extension;

    FileKind(String contentType, String extension) {
        this.contentType = contentType;
        this.extension = extension;
    }

    /** The type a download is sent with. */
    public String contentType() {
        return contentType;
    }

    /** The ending of the made name of a download, without the dot. */
    public String extension() {
        return extension;
    }

    public boolean isPicture() {
        return this != PDF;
    }
}
