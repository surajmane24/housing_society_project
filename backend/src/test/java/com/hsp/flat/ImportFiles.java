package com.hsp.flat;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.spreadsheet.SpreadsheetWriter;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.flat.service.FlatSheets;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Test helper of the import and export tests: builds template files from rows and posts them as the browser does. */
public final class ImportFiles {

    static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private ImportFiles() {
    }

    /** A flat row of the template; {@code null} cells stay empty. */
    public static List<Object> flat(String wing, String wingName, String number, Object floor, String type, String use, Object area, String share, String lives) {
        return Arrays.asList(wing, wingName, number, floor, type, use, area, share, lives);
    }

    public static List<Object> flat(String wing, String number) {
        return flat(wing, null, number, 2, "2BHK", "Residential", 850, null, "Y");
    }

    /**
     * A residents row: wing, flat, relation, family relation, name, mobile, email, primary, move-in, agreement start, end, police. The address is the
     * one of the test data for the number (F-025: a new person needs one); empty when the number is empty.
     */
    public static List<Object> resident(String wing, String flat, String relation, String family, String name, String mobile, String primary, String movedIn) {
        return Arrays.asList(wing, flat, relation, family, name, mobile, mobile == null ? null : TestPeople.emailOf(mobile), primary, movedIn, null, null, null);
    }

    public static byte[] file(List<List<Object>> flats, List<List<Object>> residents) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            SpreadsheetWriter.write(out, List.of(new SpreadsheetWriter.Sheet(FlatSheets.FLATS, FlatSheets.FLAT_HEADERS, flats),
                    new SpreadsheetWriter.Sheet(FlatSheets.RESIDENTS, FlatSheets.RESIDENT_HEADERS, residents),
                    new SpreadsheetWriter.Sheet("_hsp", List.of(), List.of(List.of(FlatSheets.MARKER)), true, List.of())));
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static List<List<Object>> rows(List<Object>... rows) {
        return new ArrayList<>(Arrays.asList(rows));
    }

    public static ResultActions preview(MockMvc mvc, LoggedIn who, byte[] file) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/flat-imports/preview").file(new MockMultipartFile("file", "flats.xlsx", XLSX, file))
                .header("Authorization", who.bearer()));
    }

    public static ResultActions run(MockMvc mvc, LoggedIn who, byte[] file, String hash) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/flat-imports").file(new MockMultipartFile("file", "flats.xlsx", XLSX, file))
                .param("fileHash", hash).header("Authorization", who.bearer()));
    }

    public static ResultActions errorFile(MockMvc mvc, LoggedIn who, byte[] file) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/flat-imports/error-file").file(new MockMultipartFile("file", "flats.xlsx", XLSX, file))
                .header("Authorization", who.bearer()));
    }

    /** The hash of the preview of this file (the file must be fine). */
    public static String hashOf(MockMvc mvc, LoggedIn who, byte[] file) throws Exception {
        return FlatApi.read(preview(mvc, who, file).andExpect(status().isOk()), "$.fileHash");
    }
}
