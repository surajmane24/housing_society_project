package com.hsp.common.tenancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** F-024 T-5: the MAC of the Java side is the one of {@code hsp_rls.mac}. */
class DatabaseSocietyBinderTest {

    private static final byte[] KEY = "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8);

    /**
     * Vector computed independently (node crypto: sha256(key || sha256(key || message))) and cross-checked against
     * PostgreSQL's sha256 in the integration test RowLevelSecurityIT (the database accepts the Java proof).
     */
    @Test
    void theMacIsSha256OfKeyAndSha256OfKeyAndMessage() {
        assertThat(HexFormat.of().formatHex(DatabaseSocietyBinder.mac(KEY, "society:00000000-0000-0000-0000-000000000001")))
                .isEqualTo("d3105b0576232d4074de4c41473d773eece25e31ed1813ad2b274f19392af17e");
    }

    @Test
    void theProofIsTheMacOfTheSocietyAndNeedsTheKey() {
        DatabaseSocietyBinder binder = new DatabaseSocietyBinder();
        UUID society = UUID.fromString("00000000-0000-0000-0000-000000000001");
        assertThat(binder.isReady()).isFalse();
        assertThatThrownBy(() -> binder.proof(society)).isInstanceOf(IllegalStateException.class);
    }
}
