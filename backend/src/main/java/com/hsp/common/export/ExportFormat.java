package com.hsp.common.export;

import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.ValidationFailedException;
import java.util.List;
import org.springframework.http.MediaType;

/** The kinds of file that exist (F-012 AC-11.2). There is no CSV: it would need a rule of its own for a text that starts with {@code =}. */
public enum ExportFormat {
    XLSX("xlsx", MediaType.parseMediaType(ExportFormat.XLSX_TYPE)),
    PDF("pdf", MediaType.APPLICATION_PDF);

    public static final String XLSX_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final String ending;
    private final MediaType mediaType;

    ExportFormat(String ending, MediaType mediaType) {
        this.ending = ending;
        this.mediaType = mediaType;
    }

    /** What a request says and how a file name ends. */
    public String ending() {
        return ending;
    }

    public MediaType mediaType() {
        return mediaType;
    }

    /**
     * Exactly the word of a format this address offers.
     *
     * @throws ValidationFailedException for anything else, also for nothing
     */
    public static ExportFormat parse(String text, ExportFormat... allowed) {
        for (ExportFormat f : allowed) {
            if (f.ending.equals(text)) {
                return f;
            }
        }
        throw new ValidationFailedException("Not a format of this export", List.of(new FieldViolation("format", "validation.exportFormat")));
    }
}
