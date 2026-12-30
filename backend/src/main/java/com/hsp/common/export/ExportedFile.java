package com.hsp.common.export;

import com.hsp.common.web.FileResponses;
import org.springframework.http.ResponseEntity;

/** A finished file. It exists only in memory and is sent once (AC-11.6). */
public record ExportedFile(byte[] content, String fileName, ExportFormat format) {

    /** A download that the browser must not keep and must not guess the kind of (AC-11.5). */
    public ResponseEntity<byte[]> response() {
        return FileResponses.attachment(content, fileName, format.mediaType());
    }

    @Override
    public String toString() {
        return "ExportedFile[" + fileName + ", " + content.length + " bytes]";
    }
}
