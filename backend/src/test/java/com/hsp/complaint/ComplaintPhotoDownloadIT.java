package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import com.hsp.common.testsupport.TestStorage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** F-009 T-16, R9 and H12: AC-3.8 and AC-3.14. Who may open which photo: {@code ComplaintVisibilityTableIT}, {@code ComplaintPhotoCrossIT}. */
class ComplaintPhotoDownloadIT extends ComplaintApiSupport {

    LoggedIn handler;
    LoggedIn raiser;

    @BeforeEach
    void people() {
        handler = handler();
        raiser = owner(handler, "Ramesh Kulkarni");
    }

    private static void headers(ResultActions answer, String type, String name) throws Exception {
        answer.andExpect(status().isOk()).andExpect(header().string("Content-Type", type)).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff")).andExpect(header().string("Content-Security-Policy", "default-src 'none'; sandbox"))
                .andExpect(header().string("Cross-Origin-Resource-Policy", "same-site"));
        assertThat(answer.andReturn().getResponse().getHeader("Content-Disposition")).startsWith("attachment;").contains(name).doesNotContain("photo.jpg");
    }

    @Test
    void headersAndTheMadeName() throws Exception {
        String png = read(upload(raiser, TestPhotos.png(30, 20)).andExpect(status().isCreated()), "$.id");
        String jpeg = photo(raiser);
        raise(raiser, form(null)).andExpect(status().isCreated());
        String id = read(raise(raiser, form(null, "photoIds", List.of(jpeg, png))).andExpect(status().isCreated()), "$.id");
        headers(download(raiser, MINE, id, jpeg), "image/jpeg", "complaint-C-2-1.jpg");
        headers(download(raiser, MINE, id, png), "image/png", "complaint-C-2-2.png");
        headers(download(handler, ALL, id, jpeg), "image/jpeg", "complaint-C-2-1.jpg");
        download(null, MINE, id, jpeg).andExpect(status().isUnauthorized());
        download(null, ALL, id, jpeg).andExpect(status().isUnauthorized());
        assertThat(db.queryForObject("select count(*) from audit_log where target_id = ?::uuid", Integer.class, id)).as("opening writes no audit row (design 7.4)").isEqualTo(1);
    }

    /** AC-3.8: what is stored, not only what is sent: no place, no camera, no comment, no name, and upright. */
    @Test
    void noLocationNoCameraNoNameAndUpright() throws Exception {
        byte[] taken = TestPhotos.phoneJpeg(TestPhotos.picture(400, 300, BufferedImage.TYPE_INT_RGB), 6);
        assertThat(new String(taken, StandardCharsets.ISO_8859_1)).contains(TestPhotos.GPS, TestPhotos.CAMERA, TestPhotos.COMMENT);
        ResultActions sent = send(raiser, MockMvcRequestBuilders.multipart(PHOTOS).file(new MockMultipartFile("file", "IMG_Flat_302.jpg", "image/jpeg", taken))).andExpect(status().isCreated());
        String photo = read(sent, "$.id");
        assertThat(ComplaintPhotoDownloadIT.<Integer>read(sent, "$.width")).isEqualTo(300);
        String id = read(raise(raiser, form(null, "photoIds", List.of(photo))).andExpect(status().isCreated()), "$.id");
        List<String> keys = TestStorage.keys("files/" + raiser.society().getId() + "/");
        assertThat(keys).containsExactly("files/" + raiser.society().getId() + "/COMPLAINT_PHOTO/" + photo);
        byte[] stored = TestStorage.client().getObjectAsBytes(b -> b.bucket(TestStorage.BUCKET).key(keys.getFirst())).asByteArray();
        for (byte[] bytes : List.of(stored, download(raiser, MINE, id, photo).andReturn().getResponse().getContentAsByteArray(), download(handler, ALL, id, photo).andReturn().getResponse().getContentAsByteArray())) {
            assertThat(bytes).isEqualTo(stored);
            assertThat(new String(bytes, StandardCharsets.ISO_8859_1)).doesNotContain(TestPhotos.GPS, TestPhotos.CAMERA, TestPhotos.COMMENT, "Exif", "IMG_");
            BufferedImage upright = ImageIO.read(new ByteArrayInputStream(bytes));
            assertThat(List.of(upright.getWidth(), upright.getHeight())).containsExactly(300, 400);
        }
        List<String> said = Stream.concat(Stream.of(content(sent), content(fetch(raiser, MINE + "/" + id)), content(fetch(handler, ALL + "/" + id))),
                Stream.of("stored_file", "complaint_photo", "audit_log").flatMap(t -> db.queryForList("select row_to_json(t)::text from " + t + " t where society_id = ?", String.class, raiser.society().getId()).stream())).toList();
        assertThat(said).hasSizeGreaterThanOrEqualTo(6).noneMatch(t -> Stream.of("img_", "flat_302", ".jpg").anyMatch(t.toLowerCase(Locale.ROOT)::contains));
    }

    /** A photo is no photo of a complaint before it is sent with one, not even for its uploader. */
    @Test
    void anUploadThatNothingUses() throws Exception {
        String waiting = photo(raiser);
        UUID id = complaint(raiser, null);
        refused(download(raiser, MINE, id, waiting), 404, "FILE_NOT_FOUND");
        refused(download(handler, ALL, id, waiting), 404, "FILE_NOT_FOUND");
        fetch(raiser, MINE + "/" + id + "/photos/not-an-id").andExpect(status().isBadRequest());
        fetch(raiser, PHOTOS + "/" + waiting).andExpect(status().is4xxClientError());
    }
}
