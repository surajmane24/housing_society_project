package com.hsp.common.storage.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.storage.FileKind;
import com.hsp.common.testsupport.TestPhotos;
import java.nio.charset.StandardCharsets;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** AC-2.2: the kind comes from the content. Whatever a file is called, only three contents exist for HSP. */
class FileSnifferTest {

    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    @Test
    void theThreeKinds() {
        assertThat(FileSniffer.kindOf(TestPhotos.jpeg(4, 4))).contains(FileKind.JPEG);
        assertThat(FileSniffer.kindOf(TestPhotos.png(4, 4))).contains(FileKind.PNG);
        assertThat(FileSniffer.kindOf(TestPhotos.pdf("bill"))).contains(FileKind.PDF);
        assertThat(FileSniffer.kindOf(ascii("%PDF-2.0\n...\n%%EOF"))).contains(FileKind.PDF);
    }

    static Stream<Arguments> others() {
        return Stream.of(
                Arguments.of("GIF", TestPhotos.gif(4, 4)),
                Arguments.of("HTML", ascii("<!doctype html><script>alert(1)</script>")),
                Arguments.of("HTML with a PDF inside", ascii("<html>%PDF-1.7 ... %%EOF")),
                Arguments.of("SVG", ascii("<svg xmlns='http://www.w3.org/2000/svg' onload='alert(1)'/>")),
                Arguments.of("HEIC", ascii("\0\0\0\u0018ftypheic\0\0\0\0mif1heic")),
                Arguments.of("WEBP", ascii("RIFF\u0010\0\0\0WEBPVP8 ")),
                Arguments.of("ZIP or XLSX", ascii("PK\u0003\u0004 something")),
                Arguments.of("EXE", ascii("MZ\u0090\0 This program cannot be run in DOS mode")),
                Arguments.of("BMP", ascii("BM\0\0\0\0")),
                Arguments.of("TIFF", ascii("II*\0\0\0\0\0")),
                Arguments.of("text", ascii("hello")),
                Arguments.of("two bytes of a JPEG", new byte[] {(byte) 0xFF, (byte) 0xD8}),
                Arguments.of("PDF without an end", ascii("%PDF-1.7\n1 0 obj")),
                Arguments.of("PDF whose end is too far away", ascii("%PDF-1.7\n%%EOF" + " ".repeat(1024))),
                Arguments.of("PDF of another version", ascii("%PDF-9.0\n%%EOF")),
                Arguments.of("nothing", new byte[0]));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("others")
    void everythingElseIsNotAccepted(String name, byte[] content) {
        assertThat(FileSniffer.kindOf(content)).isEmpty();
    }
}
