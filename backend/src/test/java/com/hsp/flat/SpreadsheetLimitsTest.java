package com.hsp.flat;

import static com.hsp.flat.ImportFiles.file;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.spreadsheet.SpreadsheetException;
import com.hsp.common.spreadsheet.SpreadsheetException.Reason;
import com.hsp.common.spreadsheet.SpreadsheetReader;
import com.hsp.flat.service.FlatSheets;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;

/** US-2 (B-020, design D-8): the zip limits are counted on the real unpacked bytes before the workbook is opened. */
class SpreadsheetLimitsTest {

    private static final long MAX = 50L * 1024 * 1024;

    private static List<com.hsp.common.spreadsheet.SheetSpec> specs() {
        return List.of(FlatSheets.flatsSpec(2000), FlatSheets.residentsSpec(5000));
    }

    /** Random-looking text so that the zip does not shrink it below the inflate-ratio limit. */
    private static String text(Random r, int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append((char) ('a' + r.nextInt(26)));
        }
        return sb.toString();
    }

    private static byte[] zip(List<byte[]> parts) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zo = new ZipOutputStream(out)) {
            int i = 0;
            for (byte[] part : parts) {
                zo.putNextEntry(new ZipEntry("p" + i++ + ".xml"));
                zo.write(part);
                zo.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private static byte[] random(int bytes) {
        byte[] b = new byte[bytes];
        new Random(7).nextBytes(b);
        return b;
    }

    private static Reason reasonOf(byte[] data) {
        return catchThrowableOfType(data).reason();
    }

    private static SpreadsheetException catchThrowableOfType(byte[] data) {
        try {
            SpreadsheetReader.read(data, MAX, FlatSheets.MARKER, specs());
        } catch (SpreadsheetException e) {
            return e;
        }
        throw new AssertionError("expected a SpreadsheetException");
    }

    @Test
    void moreThan40PartsIsRefused() throws Exception {
        List<byte[]> parts = new ArrayList<>();
        for (int i = 0; i < 41; i++) {
            parts.add(new byte[] {1});
        }
        assertThat(reasonOf(zip(parts))).isEqualTo(Reason.UNPACKED_TOO_LARGE);
    }

    @Test
    void onePartOverSixMiBIsRefused() throws Exception {
        byte[] data = zip(List.of(new byte[6 * 1024 * 1024 + 1]));
        assertThat(reasonOf(data)).isEqualTo(Reason.UNPACKED_TOO_LARGE);
    }

    @Test
    void partsOverEightMiBInTotalAreRefused() throws Exception {
        byte[] data = zip(List.of(new byte[5 * 1024 * 1024], new byte[4 * 1024 * 1024]));
        assertThat(reasonOf(data)).isEqualTo(Reason.UNPACKED_TOO_LARGE);
    }

    @Test
    void anEntryWithADataDescriptorIsCountedByItsRealBytes() throws Exception {
        // ZipOutputStream writes DEFLATED entries with size 0 in the local header and the real size in a data descriptor.
        byte[] data = zip(List.of(random(7 * 1024 * 1024)));
        assertThat(reasonOf(data)).isEqualTo(Reason.UNPACKED_TOO_LARGE);
    }

    @Test
    void aBrokenZipIsUnreadableNotTooLarge() {
        byte[] data = new byte[] {'P', 'K', 3, 4, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10};
        assertThatThrownBy(() -> SpreadsheetReader.read(data, MAX, FlatSheets.MARKER, specs())).isInstanceOf(SpreadsheetException.class);
    }

    @Test
    void theLargestValidFileIsReadWithoutError() {
        Random r = new Random(3);
        List<List<Object>> flats = new ArrayList<>();
        for (int i = 0; i < 2000; i++) {
            flats.add(Arrays.asList(text(r, 10), text(r, 100), text(r, 20) + i, 2, text(r, 20), "Residential", 850, "1.5", "Y"));
        }
        List<List<Object>> residents = new ArrayList<>();
        for (int i = 0; i < 5000; i++) {
            residents.add(Arrays.asList(text(r, 10), text(r, 20) + i, "Owner", null, text(r, 100), "+919000000" + (100 + i % 900), text(r, 252), "Y", "2020-01-01", null, null, null));
        }
        byte[] data = file(flats, residents);
        assertThatCode(() -> SpreadsheetReader.read(data, MAX, FlatSheets.MARKER, specs())).doesNotThrowAnyException();
    }
}
