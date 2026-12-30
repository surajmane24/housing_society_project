package com.hsp.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.FaultyObjectStore.Call;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

/** F-007 US-2: bill files (E11 to E13). The rules of the file store itself are in {@code FileStorageServiceIT}. */
class ExpenseFilesIT extends ExpenseApiSupport {

    /** AC-2.2: the content decides, not the name or the claimed type. */
    @Test
    void refusals() throws Exception {
        LoggedIn a = treasurer();
        String html = "<html><script>alert(1)</script></html>";
        for (byte[] wrong : List.of(html.getBytes(StandardCharsets.UTF_8), TestPhotos.gif(5, 5), "<svg xmlns='http://www.w3.org/2000/svg'/>".getBytes(StandardCharsets.UTF_8),
                new byte[] {'M', 'Z', 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12}, TestPhotos.hugePng(8000, 7000))) {
            refused(upload(a, "bill.jpg", "image/jpeg", wrong), 422, "FILE_REFUSED").andExpect(jsonPath("$.reason").isNotEmpty());
        }
        refused(upload(a, "bill.pdf", "application/pdf", new byte[0]), 422, "FILE_REFUSED").andExpect(jsonPath("$.reason").value("EMPTY"));
        byte[] large = java.util.Arrays.copyOf(TestPhotos.pdf("large"), 5 * 1024 * 1024 + 1);
        refused(upload(a, "bill.pdf", "application/pdf", large), 413, "FILE_TOO_LARGE");
        assertThat(count("stored_file", a)).isZero();
        // a right content with a wrong name and type is fine
        upload(a, "virus.exe", "text/html", TestPhotos.png(30, 20)).andExpect(status().isCreated()).andExpect(jsonPath("$.kind").value("PNG")).andExpect(jsonPath("$.width").value(30))
                .andExpect(jsonPath("$.height").value(20)).andExpect(jsonPath("$.sizeBytes").isNumber());
    }

    /** AC-2.4: a phone photo lying on its side, with the place, the camera and a comment. */
    @Test
    void downloadHasNoMetadata() throws Exception {
        LoggedIn a = treasurer();
        byte[] photo = TestPhotos.phoneJpeg(TestPhotos.picture(400, 300, BufferedImage.TYPE_INT_RGB), 6);
        assertThat(new String(photo, StandardCharsets.ISO_8859_1)).contains(TestPhotos.GPS, TestPhotos.CAMERA, TestPhotos.COMMENT);
        String file = read(upload(a, "IMG_1.jpg", "image/jpeg", photo).andExpect(status().isCreated()), "$.id");
        String id = expense(a, "fileIds", List.of(file));
        byte[] back = download(a, id, file).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(back, StandardCharsets.ISO_8859_1)).doesNotContain(TestPhotos.GPS, TestPhotos.CAMERA, TestPhotos.COMMENT, "Exif", "http://ns.adobe.com");
        BufferedImage upright = ImageIO.read(new ByteArrayInputStream(back));
        assertThat(upright.getWidth()).isEqualTo(300);
        assertThat(upright.getHeight()).isEqualTo(400);
    }

    /** AC-B069.2, .3: the first of three is taken away and one is added at the end: it is the last one, for everybody who sees the expense. */
    @Test
    void theFilesStandInTheOrderOfTheForm() throws Exception {
        LoggedIn a = treasurer();
        String one = pdf(a);
        String two = pdf(a);
        String three = pdf(a);
        String id = expense(a, "fileIds", List.of(one, two, three));
        String added = pdf(a);
        change(a, id, 0, "fileIds", List.of(two, three, added)).andExpect(status().isOk());
        LoggedIn colleague = login.active(a.society(), java.util.Set.of(com.hsp.common.security.Role.TREASURER));
        for (LoggedIn who : List.of(a, colleague)) {
            fetch(who, API + "/" + id).andExpect(status().isOk()).andExpect(jsonPath("$.files[*].id", contains(two, three, added))).andExpect(jsonPath("$.files[*].position", contains(1, 2, 3)));
        }
        download(a, id, added).andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, org.hamcrest.Matchers.containsString("-3.pdf")));
    }

    /** AC-2.5: the name of the user is nowhere; the download has a made one with the place of the file. */
    @Test
    void madeName() throws Exception {
        LoggedIn a = treasurer();
        String name = "Ramesh salary Dec.pdf";
        var uploaded = upload(a, name, "application/pdf", TestPhotos.pdf("one")).andExpect(status().isCreated());
        assertThat(uploaded.andReturn().getResponse().getContentAsString()).doesNotContain("Ramesh");
        String pdf = read(uploaded, "$.id");
        String png = read(upload(a, "../../x.png", "image/png", TestPhotos.png(5, 5)), "$.id");
        String jpg = read(upload(a, "x", "image/jpeg", TestPhotos.jpeg(5, 5)), "$.id");
        String id = expense(a, "expenseDate", today().minusDays(3).toString(), "fileIds", List.of(pdf, png, jpg));
        String day = today().minusDays(3).toString();
        for (String[] f : new String[][] {{pdf, "1.pdf", "application/pdf"}, {png, "2.png", "image/png"}, {jpg, "3.jpg", "image/jpeg"}}) {
            download(a, id, f[0]).andExpect(status().isOk()).andExpect(header().string(HttpHeaders.CONTENT_TYPE, f[2]))
                    .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, org.hamcrest.Matchers.containsString("expense-" + day + "-" + f[1])));
        }
        assertThat(db.queryForList("select row_to_json(f)::text from stored_file f where society_id = ?", String.class, a.society().getId())).noneMatch(r -> r.contains("Ramesh"));
    }

    /** AC-2.6. */
    @Test
    void headers() throws Exception {
        LoggedIn a = treasurer();
        String file = pdf(a);
        String id = expense(a, "fileIds", List.of(file));
        download(a, id, file).andExpect(status().isOk()).andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment;")))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store"))).andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; sandbox")).andExpect(header().string("Cross-Origin-Resource-Policy", "same-site"));
    }

    /** AC-2.7, AC-2.8: there is no way to a file without a login. */
    @Test
    void noLogin401() throws Exception {
        LoggedIn a = treasurer();
        String file = pdf(a);
        String id = expense(a, "fileIds", List.of(file));
        download(null, id, file).andExpect(status().isUnauthorized());
        upload(null, "bill.pdf", "application/pdf", TestPhotos.pdf("x")).andExpect(status().isUnauthorized());
        discard(null, file).andExpect(status().isUnauthorized());
    }

    /** AC-2.7, AC-9.3: a file belongs to its uploader, then to one expense; every other id is "not found". */
    @Test
    void aFileIsUsedOnceByItsUploader() throws Exception {
        LoggedIn a = treasurer();
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        String file = pdf(a);
        refused(create(b, form("fileIds", List.of(file))), 404, "FILE_NOT_FOUND");
        refused(create(treasurer(), form("fileIds", List.of(file))), 404, "FILE_NOT_FOUND");
        String id = expense(a, "fileIds", List.of(file));
        refused(create(a, form("fileIds", List.of(file))), 404, "FILE_NOT_FOUND");
        String other = expense(a);
        refused(download(a, other, file), 404, "FILE_NOT_FOUND");
        refused(download(a, id, UUID.randomUUID().toString()), 404, "FILE_NOT_FOUND");
        refused(download(a, UUID.randomUUID().toString(), file), 404, "NOT_FOUND");
        download(b, id, file).andExpect(status().isOk());
        // an unattached file is not readable even by its uploader
        refused(download(a, id, pdf(a)), 404, "FILE_NOT_FOUND");
    }

    /** Only an own file that no expense uses can be taken back. */
    @Test
    void discardBeforeSaving() throws Exception {
        LoggedIn a = treasurer();
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        String file = pdf(a);
        refused(discard(b, file), 404, "FILE_NOT_FOUND");
        discard(a, file).andExpect(status().isNoContent());
        refused(discard(a, file), 404, "FILE_NOT_FOUND");
        refused(create(a, form("fileIds", List.of(file))), 404, "FILE_NOT_FOUND");
        String used = pdf(a);
        expense(a, "fileIds", List.of(used));
        refused(discard(a, used), 404, "FILE_NOT_FOUND");
        assertThat(fileStatus(used)).isEqualTo("ATTACHED");
    }

    /** AC-2.9: from the next request on. */
    @Test
    void afterDeactivation() throws Exception {
        LoggedIn a = treasurer();
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        LoggedIn c = colleague(a, "Meena Shah", Role.TREASURER, Role.OWNER);
        String file = pdf(a);
        String id = expense(a, "fileIds", List.of(file));
        download(b, id, file).andExpect(status().isOk());
        download(c, id, file).andExpect(status().isOk());
        db.update("update society_member set status = 'DEACTIVATED' where id = ?", b.member().getId());
        db.update("update society_member set roles = '{OWNER}' where id = ?", c.member().getId());
        download(b, id, file).andExpect(status().is(org.hamcrest.Matchers.oneOf(401, 403)));
        refused(download(c, id, file), 403, "FORBIDDEN");
    }

    /** AC-2.11. */
    @Test
    void cancelledStillReadable() throws Exception {
        LoggedIn a = treasurer();
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        String file = pdf(a);
        approval(a, true);
        String id = expense(a, "fileIds", List.of(file));
        decided(id, "REJECTED", b);
        download(b, id, file).andExpect(status().isOk());
        cancel(a, id, 1, "typed twice").andExpect(status().isOk()).andExpect(jsonPath("$.files.length()").value(1));
        download(b, id, file).andExpect(status().isOk());
        assertThat(fileStatus(file)).isEqualTo("ATTACHED");
    }

    /** AC-2.12. */
    @Test
    void whenTheStorageIsDown() throws Exception {
        LoggedIn a = treasurer();
        String file = pdf(a);
        String id = expense(a, "fileIds", List.of(file));
        store.failOn(Call.PUT, Call.GET);
        refused(upload(a, "bill.pdf", "application/pdf", TestPhotos.pdf("y")), 503, "FILE_STORAGE_UNAVAILABLE");
        refused(download(a, id, file), 503, "FILE_STORAGE_UNAVAILABLE");
        // a save never needs the storage: the files were uploaded before
        change(a, id, 0, "amount", "1", "fileIds", List.of(file)).andExpect(status().isOk()).andExpect(jsonPath("$.files.length()").value(1));
    }

    /** AC-2.13, and the limit for one hour has a text of its own (the code speaks of login codes elsewhere). */
    @Test
    void tooManyUploads() throws Exception {
        LoggedIn a = treasurer();
        String last = null;
        for (int i = 0; i < 20; i++) {
            last = pdf(a);
        }
        refused(upload(a, "bill.pdf", "application/pdf", TestPhotos.pdf("21")), 409, "FILE_LIMIT_REACHED");
        discard(a, last).andExpect(status().isNoContent());
        pdf(a);
        db.update("update stored_file set status = 'REMOVED', removed_at = now(), remove_reason = 'DISCARDED' where society_id = ? and status <> 'REMOVED'", a.society().getId());
        // B-063: the 21st try above was refused and counts too, so 38 more make 60
        for (int i = 0; i < 38; i++) {
            discard(a, pdf(a)).andExpect(status().isNoContent());
        }
        refused(upload(a, "bill.pdf", "application/pdf", TestPhotos.pdf("61")), 429, "RATE_LIMITED").andExpect(jsonPath("$.retryAfterSeconds").isNumber())
                .andExpect(jsonPath("$.detail").value("You uploaded too many files in one hour. Please wait and try again later."));
    }
}
