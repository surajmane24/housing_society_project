package com.hsp.flat;

import static com.hsp.flat.ImportFiles.file;
import static com.hsp.flat.ImportFiles.flat;
import static com.hsp.flat.ImportFiles.rows;
import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.spreadsheet.SpreadsheetException;
import com.hsp.common.spreadsheet.SpreadsheetReader;
import com.hsp.flat.service.FlatSheets;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;

/** Security tester, F-003 slice C: hostile XML inside the .xlsx (XXE, entity expansion, external links, many big parts). No database. */
class SpreadsheetHostileXmlSecTest {

    private static final String PROLOG = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>";

    private static byte[] rewrite(byte[] zip, BiFunction<String, String, String> change) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        java.nio.file.Path tmp = java.nio.file.Files.createTempFile("sec", ".xlsx");
        java.nio.file.Files.write(tmp, zip);
        try (java.util.zip.ZipFile in = new java.util.zip.ZipFile(tmp.toFile()); ZipOutputStream zo = new ZipOutputStream(out)) {
            for (var en = in.entries(); en.hasMoreElements();) {
                ZipEntry e = en.nextElement();
                byte[] content = in.getInputStream(e).readAllBytes();
                String name = e.getName();
                if (name.endsWith(".xml") || name.endsWith(".rels")) {
                    content = change.apply(name, new String(content, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
                }
                zo.putNextEntry(new ZipEntry(name));
                zo.write(content);
                zo.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private static String outcome(byte[] data) {
        try {
            SpreadsheetReader.Result r = SpreadsheetReader.read(data, 5 * 1024 * 1024, FlatSheets.MARKER,
                    List.of(FlatSheets.flatsSpec(2000), FlatSheets.residentsSpec(5000)));
            return "READ " + r.sheets().get("Flats").size();
        } catch (SpreadsheetException e) {
            return "REFUSED " + e.reason();
        } catch (Throwable t) {
            return "THROWN " + t.getClass().getName();
        }
    }

    private static byte[] good() {
        return file(rows(flat("A", "1")), rows());
    }

    @Test
    void anExternalEntityInTheSheetXmlIsNeverFetchedAndNeverRead() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            hits.incrementAndGet();
            ex.sendResponseHeaders(200, 0);
            ex.close();
        });
        server.start();
        try {
            int port = server.getAddress().getPort();
            String dtd = "<!DOCTYPE worksheet [<!ENTITY xxe SYSTEM \"http://127.0.0.1:" + port + "/x\"><!ENTITY f SYSTEM \"file:///C:/Windows/win.ini\">"
                    + "<!ENTITY % p SYSTEM \"http://127.0.0.1:" + port + "/p.dtd\"> %p;]>";
            for (String part : List.of("xl/worksheets/sheet1.xml", "xl/workbook.xml", "xl/sharedStrings.xml", "[Content_Types].xml", "xl/styles.xml")) {
                byte[] evil = rewrite(good(), (n, xml) -> n.equals(part) ? xml.replaceFirst("(<\\?xml[^>]*\\?>)", "$1" + dtd.replace("$", "")) : xml);
                String result = outcome(evil);
                System.out.println("SEC XXE part=" + part + " -> " + result);
                assertThat(result).as(part).doesNotStartWith("READ").doesNotStartWith("THROWN");
            }
            // an entity used inside a cell value
            byte[] inCell = rewrite(good(), (n, xml) -> n.equals("xl/worksheets/sheet1.xml")
                    ? xml.replaceFirst("(<\\?xml[^>]*\\?>)", "$1<!DOCTYPE worksheet [<!ENTITY f SYSTEM \"file:///C:/Windows/win.ini\">]>").replaceFirst("<v>", "<v>&f;") : xml);
            System.out.println("SEC XXE in cell -> " + outcome(inCell));
            assertThat(outcome(inCell)).doesNotStartWith("READ");
            assertThat(hits.get()).as("outgoing requests made by the parser").isZero();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void anEntityExpansionBombIsStoppedFast() throws Exception {
        StringBuilder dtd = new StringBuilder("<!DOCTYPE worksheet [<!ENTITY a0 \"lol\">");
        for (int i = 1; i <= 9; i++) {
            dtd.append("<!ENTITY a").append(i).append(" \"");
            for (int k = 0; k < 10; k++) {
                dtd.append("&a").append(i - 1).append(";");
            }
            dtd.append("\">");
        }
        dtd.append("]>");
        for (String part : List.of("xl/worksheets/sheet1.xml", "xl/workbook.xml", "xl/sharedStrings.xml")) {
            byte[] evil = rewrite(good(), (n, xml) -> n.equals(part) ? xml.replaceFirst("(<\\?xml[^>]*\\?>)", "$1" + dtd).replaceFirst("<(/?)(c|si)>", "<$1$2>&a9;") : xml);
            long t0 = System.nanoTime();
            String result = outcome(evil);
            long ms = (System.nanoTime() - t0) / 1_000_000;
            System.out.println("SEC billion-laughs part=" + part + " -> " + result + " in " + ms + " ms");
            assertThat(result).doesNotStartWith("READ").doesNotStartWith("THROWN");
            assertThat(ms).isLessThan(5_000);
        }
    }

    @Test
    void anExternalLinkRelationshipIsNeverFollowed() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            hits.incrementAndGet();
            ex.sendResponseHeaders(200, 0);
            ex.close();
        });
        server.start();
        try {
            int port = server.getAddress().getPort();
            byte[] evil = rewrite(good(), (n, xml) -> n.equals("xl/worksheets/_rels/sheet1.xml.rels") || n.equals("xl/_rels/workbook.xml.rels")
                    ? xml.replace("</Relationships>", "<Relationship Id=\"rIdX\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/externalLink\" Target=\"http://127.0.0.1:" + port
                            + "/ext.xlsx\" TargetMode=\"External\"/><Relationship Id=\"rIdY\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/hyperlink\" Target=\"file:///C:/Windows/win.ini\" TargetMode=\"External\"/></Relationships>")
                    : xml);
            String result = outcome(evil);
            System.out.println("SEC external link -> " + result + " hits=" + hits.get());
            assertThat(result).doesNotStartWith("THROWN");
            assertThat(hits.get()).isZero();
        } finally {
            server.stop(0);
        }
    }

    /** Many sheets, each just under the entry limit and just over the ratio: what does one 5 MB upload cost in time and memory? */
    @Test
    void manyBigPartsUnderTheRatioCostWhat() throws Exception {
        Random rnd = new Random(1);
        StringBuilder chunk = new StringBuilder();
        String filler = "A".repeat(400);
        int target = 18 * 1024 * 1024;
        StringBuilder pad = new StringBuilder(target + 1000);
        while (pad.length() < target) {
            for (int i = 0; i < 6; i++) {
                pad.append((char) ('a' + rnd.nextInt(26)));
            }
            pad.append(filler);
        }
        String comment = "<!--" + pad + "-->";
        byte[] base = good();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        java.nio.file.Path tmp2 = java.nio.file.Files.createTempFile("sec", ".xlsx");
        java.nio.file.Files.write(tmp2, base);
        try (java.util.zip.ZipFile in = new java.util.zip.ZipFile(tmp2.toFile()); ZipOutputStream zo = new ZipOutputStream(out)) {
            for (var en = in.entries(); en.hasMoreElements();) {
                ZipEntry e = en.nextElement();
                byte[] content = in.getInputStream(e).readAllBytes();
                String name = e.getName();
                if (name.equals("xl/worksheets/sheet1.xml") || name.equals("xl/worksheets/sheet2.xml")) {
                    content = new String(content, StandardCharsets.UTF_8).replace("<sheetData>", comment + "<sheetData>").getBytes(StandardCharsets.UTF_8);
                }
                zo.putNextEntry(new ZipEntry(name));
                zo.write(content);
                zo.closeEntry();
            }
        }
        byte[] bomb = out.toByteArray();
        Runtime rt = Runtime.getRuntime();
        System.gc();
        long before = rt.totalMemory() - rt.freeMemory();
        long t0 = System.nanoTime();
        String result = outcome(bomb);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        long after = rt.totalMemory() - rt.freeMemory();
        System.out.println("SEC two 18 MB sheets, file " + bomb.length + " bytes (" + (pad.length() / bomb.length * 2) + ":1) -> " + result + " in " + ms + " ms, heap delta MB " + (after - before) / 1_000_000 + ", max " + rt.maxMemory() / 1_000_000);
        assertThat(bomb.length).isLessThan(5 * 1024 * 1024);
        assertThat(result).doesNotStartWith("THROWN");
    }
}
