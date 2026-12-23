package com.hsp.common.storage.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.TestPhotos;
import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** AC-2.4: one number is read from the metadata, and nothing odd in there can break an upload. */
class ExifOrientationTest {

    private static byte[] with(byte[] exif) {
        return TestPhotos.withSegments(TestPhotos.jpeg(8, 8), TestPhotos.segment(0xE1, exif));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5, 6, 7, 8})
    void bothByteOrders(int orientation) {
        assertThat(ExifOrientation.of(with(TestPhotos.exif(orientation, false)))).isEqualTo(orientation);
        assertThat(ExifOrientation.of(with(TestPhotos.exif(orientation, true)))).isEqualTo(orientation);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 9, 255, -1})
    void aValueThatDoesNotExistIsAsItIs(int orientation) {
        assertThat(ExifOrientation.of(with(TestPhotos.exif(orientation, false)))).isEqualTo(1);
    }

    @Test
    void noExifIsAsItIs() {
        assertThat(ExifOrientation.of(TestPhotos.jpeg(8, 8))).isEqualTo(1);
        assertThat(ExifOrientation.of(new byte[0])).isEqualTo(1);
        assertThat(ExifOrientation.of(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})).isEqualTo(1);
    }

    @Test
    void offsetsOutsideTheSegmentAreAsItIs() {
        for (int at : new int[] {10, 14}) { // offset of the directory; number of entries
            byte[] exif = TestPhotos.exif(6, false);
            Arrays.fill(exif, at, at + 2, (byte) 0xFF);
            assertThat(ExifOrientation.of(with(exif))).isBetween(1, 6);
        }
        byte[] negative = TestPhotos.exif(6, false);
        Arrays.fill(negative, 10, 14, (byte) 0xFF);
        assertThat(ExifOrientation.of(with(negative))).isEqualTo(1);
    }

    /** Cut at every length, and 3,000 times with random damage: always an answer from 1 to 8, never an exception. */
    @Test
    void damagedExifNeverThrows() {
        byte[] good = with(TestPhotos.exif(6, true));
        for (int length = 0; length <= good.length; length++) {
            assertThat(ExifOrientation.of(Arrays.copyOf(good, length))).isBetween(1, 8);
        }
        Random random = new Random(3);
        for (int i = 0; i < 3000; i++) {
            byte[] damaged = good.clone();
            for (int n = 0; n < 6; n++) {
                damaged[2 + random.nextInt(80)] = (byte) random.nextInt(256);
            }
            assertThat(ExifOrientation.of(damaged)).isBetween(1, 8);
            JpegSegments.isComplete(damaged);
        }
    }
}
