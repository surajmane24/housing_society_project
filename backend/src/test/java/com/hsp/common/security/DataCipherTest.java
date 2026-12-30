package com.hsp.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.hsp.common.security.DataCipher.Sealed;
import com.hsp.common.security.DataCipher.Unreadable;
import com.hsp.common.security.DataCipher.UnreadableException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** B-044: what is stored opens only with its key, in its own row and column, and unchanged. */
class DataCipherTest {

    private static final String PLACE = "table.column";
    private static final String TEXT = "fcm-token:APA91b_x-1";
    private static final UUID ROW = UUID.randomUUID();
    private static final String ONE = key("one");
    private static final String TWO = key("two");

    static String key(String name) {
        return Base64.getEncoder().encodeToString((name + "-".repeat(32)).substring(0, 32).getBytes(StandardCharsets.UTF_8));
    }

    private static DataCipher cipher(String key, int number, String old) {
        return new DataCipher(DataKeys.of(key, String.valueOf(number), old));
    }

    private static Unreadable reason(DataCipher cipher, String place, UUID row, Sealed sealed) {
        return catchThrowableOfType(UnreadableException.class, () -> cipher.open(place, row, sealed)).reason();
    }

    @Test
    void opensInItsOwnRowOnly() throws Exception {
        DataCipher cipher = cipher(ONE, 1, null);
        Sealed sealed = cipher.seal(PLACE, ROW, TEXT);
        assertThat(sealed.key()).isEqualTo(1);
        assertThat(sealed.bytes()).hasSize(12 + TEXT.length() + 16);
        assertThat(new String(sealed.bytes(), StandardCharsets.ISO_8859_1)).doesNotContain("APA91b");
        assertThat(cipher.open(PLACE, ROW, sealed)).isEqualTo(TEXT);
        assertThat(reason(cipher, PLACE, UUID.randomUUID(), sealed)).as("copied to another row").isEqualTo(Unreadable.KEY_WRONG);
        assertThat(reason(cipher, "table.other", ROW, sealed)).as("copied to another column").isEqualTo(Unreadable.KEY_WRONG);
    }

    @Test
    void everyChangedByteIsNoticed() {
        DataCipher cipher = cipher(ONE, 1, null);
        Sealed sealed = cipher.seal(PLACE, ROW, TEXT);
        for (int i = 0; i < sealed.bytes().length; i++) {
            byte[] changed = sealed.bytes().clone();
            changed[i] ^= 1;
            assertThat(reason(cipher, PLACE, ROW, new Sealed(changed, 1))).as("byte " + i).isEqualTo(Unreadable.KEY_WRONG);
        }
        for (int length : new int[] {0, 5, 12, 28}) {
            assertThat(reason(cipher, PLACE, ROW, new Sealed(java.util.Arrays.copyOf(sealed.bytes(), length), 1))).as("cut to " + length).isEqualTo(Unreadable.KEY_WRONG);
        }
    }

    @Test
    void equalTextsNeverLookEqual() {
        DataCipher cipher = cipher(ONE, 1, null);
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 500; i++) {
            seen.add(Base64.getEncoder().encodeToString(cipher.seal(PLACE, ROW, TEXT).bytes()));
        }
        assertThat(seen).hasSize(500);
    }

    @Test
    void aFormerKeyStillOpensAndAMissingOrWrongOneSaysWhich() throws Exception {
        Sealed sealed = cipher(ONE, 1, null).seal(PLACE, ROW, TEXT);
        DataCipher both = cipher(TWO, 2, "1:" + ONE);
        assertThat(both.open(PLACE, ROW, sealed)).isEqualTo(TEXT);
        assertThat(both.seal(PLACE, ROW, TEXT).key()).as("new values get the new key").isEqualTo(2);
        assertThat(reason(cipher(TWO, 2, ""), PLACE, ROW, sealed)).isEqualTo(Unreadable.KEY_MISSING);
        assertThat(reason(cipher(TWO, 1, ""), PLACE, ROW, sealed)).isEqualTo(Unreadable.KEY_WRONG);
    }

    /** No key and no text in a message or in a toString. */
    @Test
    void nothingTellsAKeyOrAText() {
        assertThatThrownBy(() -> DataKeys.of(ONE + "x", "0", "7:" + TWO + "x")).hasMessageContaining("HSP_DATA_KEY").hasMessageContaining("HSP_DATA_KEY_ID")
                .hasMessageContaining("HSP_DATA_KEY_OLD").message().doesNotContain(ONE).doesNotContain(TWO);
        assertThatThrownBy(() -> DataKeys.of("", null, null)).hasMessage("HSP_DATA_KEY is required");
        assertThatThrownBy(() -> DataKeys.of(ONE, "2", "1:" + TWO + ",1:" + ONE)).message().contains("a second time").doesNotContain(ONE).doesNotContain(TWO);
        assertThat(DataKeys.of(ONE, "2", "1:" + TWO).toString()).doesNotContain(ONE).doesNotContain(TWO);
        assertThat(cipher(ONE, 1, null).seal(PLACE, ROW, TEXT).toString()).isEqualTo("Sealed[key 1]");
        assertThat(catchThrowableOfType(UnreadableException.class, () -> cipher(TWO, 1, null).open(PLACE, ROW, cipher(ONE, 1, null).seal(PLACE, ROW, TEXT)))).hasMessage("KEY_WRONG").hasNoCause();
    }
}
