package com.hsp.common.storage.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.limit.LimitRows;
import com.hsp.common.security.Role;
import com.hsp.common.storage.FileStorageService;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import java.time.Duration;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** AC-B004.9 (F-009 SEC-2): a person with 5 pictures in an hour that ended at the time limit gets no further place for a picture until the oldest is an hour old. */
class HeavyPictureLimitIT extends UploadTriesSupport {

    private static final byte[] HEAVY = TestPhotos.tinyJpeg(0xC2, 2000, 2000, new int[] {0x11}, 50);
    private static final byte[] PHOTO = TestPhotos.jpeg(TestPhotos.picture(200, 100, java.awt.image.BufferedImage.TYPE_INT_RGB), false);

    @AfterEach
    void reset() {
        clock.reset();
    }

    /** A server whose decoder has no time at all: every picture ends at the limit. */
    private FileStorageService hurried(CountingCheck check) {
        return server(check, new UploadTurns());
    }

    private void endsAtTheTimeLimit(FileStorageService server, LoggedIn who) {
        assertThat(refused(ErrorCode.FILE_REFUSED, () -> upload(server, who, BILLS, HEAVY)).properties()).containsEntry("reason", "TOOK_TOO_LONG");
    }

    private HspException noPlace(FileStorageService server, LoggedIn who) {
        HspException e = refused(ErrorCode.RATE_LIMITED, () -> upload(server, who, BILLS, PHOTO));
        assertThat(e.properties()).containsEntry("limit", "heavy-picture");
        return e;
    }

    @Test
    void theSixthPictureNeverReachesTheDecoderOnAnyServer() {
        LoggedIn a = treasurer();
        CountingCheck check = countingCheck(Duration.ZERO);
        for (int i = 0; i < 5; i++) {
            endsAtTheTimeLimit(hurried(check), a); // a new server each time: the count is in the database
            clock.advance(Duration.ofMinutes(1));
        }
        HspException e = noPlace(hurried(check), a);
        assertThat((Long) e.properties().get("retryAfterSeconds")).isBetween(54 * 60L, 55 * 60L + 1);
        HspException again = noPlace(storage, a);
        SocietyContext.runAs(a.society().getId(), () -> { // as the error handler does it
            LimitRows.recordRefusal(e);
            LimitRows.recordRefusal(again);
            return null;
        });
        assertThat(check.calls).hasValue(5);
        assertThat(LimitRows.recorded(a.society().getId())).as("recorded once").containsExactly("heavy-picture");
        assertThat(counted(a)).as("a refused one is a try like every other (B-063)").isEqualTo(7);

        upload(storage, a, BILLS, TestPhotos.pdf("a PDF needs no place for pictures"));
        upload(storage, login.active(a.society(), Set.of(Role.TREASURER)), BILLS, PHOTO);
        clock.advance(Duration.ofMinutes(56));
        upload(storage, a, BILLS, PHOTO);
    }

    /** Only the time limit counts: a picture that is refused for its content, or that meets a busy server, does not keep a place busy. */
    @Test
    void picturesRefusedForAnotherReasonDoNotCount() {
        LoggedIn a = treasurer();
        for (int i = 0; i < 6; i++) {
            refused(ErrorCode.FILE_REFUSED, () -> upload(storage, a, BILLS, TestPhotos.manyScans(1000)));
            refused(ErrorCode.FILE_REFUSED, () -> upload(storage, a, BILLS, TestPhotos.fullDetailHuge()));
        }
        assertThat(LimitRows.counted(a, "HEAVY_PICTURE")).isZero();
        upload(storage, a, BILLS, PHOTO);
    }
}
