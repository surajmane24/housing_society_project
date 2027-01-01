package com.hsp.statement.reading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.spreadsheet.GridLimits;
import com.hsp.statement.reading.StatementFiles.FileType;
import com.hsp.statement.reading.StatementFiles.Refusal;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Properties;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.junit.jupiter.api.Test;

/** F-012.1 T-4 (AC-2.6): the kind of a file is its content, and every refusal says what to do in three languages. */
class StatementFilesTest {

    private static byte[] bytes(String latin1) {
        return latin1.getBytes(StandardCharsets.ISO_8859_1);
    }

    private static void refused(byte[] file, GridLimits limits, Refusal reason) {
        assertThatThrownBy(() -> StatementFiles.read(file, limits)).as(reason.name()).isInstanceOfSatisfying(HspException.class, e -> {
            assertThat(e.code()).isEqualTo(ErrorCode.STATEMENT_FILE_REFUSED);
            assertThat(e.properties()).containsEntry("reason", reason.name());
            assertThat(e.detailKey()).isEqualTo("error.STATEMENT_FILE_REFUSED." + reason);
            assertThat(e.getCause()).isNull();
        });
    }

    @Test
    void theContentDecides() throws IOException {
        refused(bytes("%PDF-1.7 a,b,c"), Tables.LIMITS, Refusal.PDF);
        refused(bytes("\u00ff\u00d8\u00ff\u00e0 a,b,c"), Tables.LIMITS, Refusal.PICTURE);
        refused(bytes("\u0089PNG a,b,c"), Tables.LIMITS, Refusal.PICTURE);
        refused(bytes("GIF89a a,b,c"), Tables.LIMITS, Refusal.PICTURE);
        refused(bytes("RIFF1234WEBP a,b,c"), Tables.LIMITS, Refusal.PICTURE);
        refused(new byte[0], Tables.LIMITS, Refusal.EMPTY);
        refused(null, Tables.LIMITS, Refusal.EMPTY);
        refused(bytes("  "), Tables.LIMITS, Refusal.EMPTY);
        refused(bytes("a,b,c\0"), Tables.LIMITS, Refusal.NOT_TEXT);
        refused(bytes("hello"), Tables.LIMITS, Refusal.UNREADABLE);
        refused(bytes("PK\u0003\u0004 and nothing"), Tables.LIMITS, Refusal.UNREADABLE);
        ByteArrayOutputStream old = new ByteArrayOutputStream();
        try (POIFSFileSystem fs = new POIFSFileSystem()) {
            fs.createDocument(new java.io.ByteArrayInputStream(new byte[] {1}), "Workbook");
            fs.writeFilesystem(old);
        }
        refused(old.toByteArray(), Tables.LIMITS, Refusal.XLS);
        assertThat(StatementFiles.read(bytes("a,b,c"), Tables.LIMITS).type()).isEqualTo(FileType.CSV);
        assertThat(StatementFiles.read(Files.readAllBytes(Path.of("../packages/shared/test-fixtures/bank-statement/made-up-statement.xlsx")), Tables.LIMITS).type()).isEqualTo(FileType.XLSX);
    }

    @Test
    void theLimits() {
        byte[] file = bytes("a,b,c\n1,2,3");
        refused(file, new GridLimits(file.length - 1, 9, 9, 9, 9, 9), Refusal.TOO_LARGE);
        refused(file, new GridLimits(99, 1, 9, 9, 9, 9), Refusal.TOO_MANY_ROWS);
        refused(file, new GridLimits(99, 9, 2, 9, 9, 9), Refusal.TOO_MANY_COLUMNS);
    }

    @Test
    void everyReasonHasItsTextInThreeLanguages() throws IOException {
        for (String language : new String[] {"", "_hi", "_mr"}) {
            Properties texts = new Properties();
            try (var in = Files.newBufferedReader(Path.of("src/main/resources/messages" + language + ".properties"))) {
                texts.load(in);
            }
            assertThat(Arrays.stream(Refusal.values()).map(r -> texts.getProperty("error.STATEMENT_FILE_REFUSED." + r))).as(language).doesNotContainNull().doesNotHaveDuplicates();
        }
    }
}
