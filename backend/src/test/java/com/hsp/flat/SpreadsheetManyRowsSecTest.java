package com.hsp.flat;

import static com.hsp.flat.ImportFiles.file;
import static com.hsp.flat.ImportFiles.flat;
import static com.hsp.flat.ImportFiles.rows;

import com.hsp.common.spreadsheet.SpreadsheetException;
import com.hsp.common.spreadsheet.SpreadsheetReader;
import com.hsp.flat.service.FlatSheets;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;

/** Security tester: one upload under 5 MB with many sheets, each just under the entry limit and just over the inflate ratio. Heap cost of the reader. */
@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "hsp.secLoad", matches = "true")
class SpreadsheetManyRowsSecTest {

    @Test
    void manySheetsUnderTheLimitsCostMemory() throws Exception {
        int extra = Integer.getInteger("sec.extraSheets", 10);
        Random rnd = new Random(1);
        StringBuilder pad = new StringBuilder();
        String filler = "A".repeat(400);
        while (pad.length() < 18 * 1024 * 1024) {
            for (int i = 0; i < 6; i++) {
                pad.append((char) ('a' + rnd.nextInt(26)));
            }
            pad.append(filler);
        }
        StringBuilder rowsXml = new StringBuilder(); for (int r = 5; rowsXml.length() < 19 * 1024 * 1024; r++) { rowsXml.append("<row r=\"").append(r).append("\"><c r=\"A").append(r).append("\" t=\"inlineStr\"><is><t>x").append(r % 97).append("</t></is></c></row>"); } String comment = "";
        byte[] base = file(rows(flat("A", "1")), rows());
        java.nio.file.Path tmp = java.nio.file.Files.createTempFile("sec", ".xlsx");
        java.nio.file.Files.write(tmp, base);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (java.util.zip.ZipFile in = new java.util.zip.ZipFile(tmp.toFile()); ZipOutputStream zo = new ZipOutputStream(out)) {
            String sheetXml = null;
            for (var en = in.entries(); en.hasMoreElements();) {
                ZipEntry e = en.nextElement();
                String name = e.getName();
                String s = new String(in.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8);
                if (name.equals("xl/worksheets/sheet1.xml")) {
                    sheetXml = s;
                }
                StringBuilder add = new StringBuilder();
                for (int i = 0; i < extra; i++) {
                    if (name.equals("xl/workbook.xml")) {
                        add.append("<sheet name=\"X").append(i).append("\" sheetId=\"").append(100 + i).append("\" r:id=\"rIdX").append(i).append("\"/>");
                    } else if (name.equals("xl/_rels/workbook.xml.rels")) {
                        add.append("<Relationship Id=\"rIdX").append(i).append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/x").append(i).append(".xml\"/>");
                    } else if (name.equals("[Content_Types].xml")) {
                        add.append("<Override PartName=\"/xl/worksheets/x").append(i).append(".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
                    }
                }
                if (name.equals("xl/workbook.xml")) {
                    s = s.replace("</sheets>", add + "</sheets>");
                } else if (name.equals("xl/_rels/workbook.xml.rels")) {
                    s = s.replace("</Relationships>", add + "</Relationships>");
                } else if (name.equals("[Content_Types].xml")) {
                    s = s.replace("</Types>", add + "</Types>");
                }
                zo.putNextEntry(new ZipEntry(name));
                zo.write(s.getBytes(StandardCharsets.UTF_8));
                zo.closeEntry();
            }
            if (sheetXml == null) {
                throw new IllegalStateException("sheet1.xml not found");
            }
            for (int i = 0; i < extra; i++) {
                zo.putNextEntry(new ZipEntry("xl/worksheets/x" + i + ".xml"));
                zo.write(sheetXml.replace("</sheetData>", rowsXml + "</sheetData>").getBytes(StandardCharsets.UTF_8));
                zo.closeEntry();
            }
        }
        byte[] bomb = out.toByteArray();
        Runtime rt = Runtime.getRuntime();
        long t0 = System.nanoTime();
        String result;
        try {
            SpreadsheetReader.read(bomb, 5 * 1024 * 1024, FlatSheets.MARKER, List.of(FlatSheets.flatsSpec(2000), FlatSheets.residentsSpec(5000)));
            result = "READ";
        } catch (SpreadsheetException e) {
            result = "REFUSED " + e.reason();
        } catch (Throwable t) {
            result = "THROWN " + t.getClass().getName();
        }
        System.out.println("SEC many sheets extra=" + extra + " file=" + bomb.length + " bytes xml=" + extra * rowsXml.length() / 1_000_000 + " MB -> " + result + " in "
                + (System.nanoTime() - t0) / 1_000_000 + " ms, max heap MB " + rt.maxMemory() / 1_000_000);
    }
}
