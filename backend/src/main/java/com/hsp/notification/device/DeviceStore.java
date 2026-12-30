package com.hsp.notification.device;

import com.hsp.common.security.DataCipher;
import com.hsp.common.security.DataCipher.Sealed;
import com.hsp.common.security.DataCipher.Unreadable;
import com.hsp.common.security.DataCipher.UnreadableException;
import com.hsp.notification.device.DeviceRegistration.Platform;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * The direct SQL of {@code device_registration} (ADR-007 amendment 2026-12-21: not a JPA entity, rows are really deleted on logout,
 * AC-7.4). Every statement runs in the caller's transaction, bound to its society (row-level security), except
 * {@link #releaseTokenElsewhere}, the narrow function {@code release_push_token} (ADR-012 amendment; only caller
 * {@code DeviceRegistrationService}), and {@link #keysInUse}, which gives counts for each society (V40). The token is written encrypted (B-044, {@link DataCipher}) and
 * found again by its keyed hash; a row from before V40 holds it readable until {@code PushTokenEncryption} has been there. A registration counts only while its login session is open and not past its end, so a phone
 * whose session ended in another way (renewal refused, another society) gets nothing either.
 */
@Component
public class DeviceStore {

    private static final String OPEN_SESSION = """
            exists (select 1 from login_session s where s.id = d.session_id and s.ended_at is null and s.expires_at > :now)""";

    private static final Logger log = LoggerFactory.getLogger(DeviceStore.class);
    /** Bound into every cipher text; never change it, or no stored token opens any more. */
    private static final String PLACE = "device_registration.push_token";

    /** The rows of one society with this key; {@code key} null: rows that are not encrypted yet. */
    public record KeyInUse(UUID society, Integer key, long devices) {}

    /** What became of a chunk of rows. {@code last} is null when there was no row left. */
    public record Chunk(int changed, int keyMissing, int keyWrong, UUID last) {}

    private record Row(UUID id, String hash, String plain, Sealed sealed) {
        /** Never a token. */
        @Override
        public String toString() {
            return "Row[" + id + "]";
        }
    }

    private static final String TOKEN_COLUMNS = "d.id, d.push_token_hash, d.push_token, d.push_token_cipher, d.push_token_key";

    private final JdbcClient jdbc;
    private final DataCipher cipher;

    public DeviceStore(JdbcClient jdbc, DataCipher cipher) {
        this.jdbc = jdbc;
        this.cipher = cipher;
    }

    /**
     * E-8, R-12: removes the registrations with this token hash in other societies (function {@code hsp_rls.release_push_token}); the
     * number removed. Only caller: {@code DeviceRegistrationService.register}.
     */
    public int releaseTokenElsewhere(String tokenHash) {
        Integer n = jdbc.sql("select hsp_rls.release_push_token(:hash)").param("hash", tokenHash).query(Integer.class).single();
        return n == null ? 0 : n;
    }

    /** Another installation in this society with the same token (another person logged in on the same phone, E-8). */
    public int deleteSameTokenOtherInstallation(String tokenHash, UUID installationId) {
        return jdbc.sql("delete from device_registration where push_token_hash = :hash and installation_id <> :installation")
                .param("hash", tokenHash).param("installation", installationId).update();
    }

    /**
     * Inserts or replaces the registration of the installation (one per installation and society): the member, the session, the token
     * and the language of the last login on that phone win. A new member on the installation counts as a new registration (its
     * {@code created_at} is new, for the limit of 10). The row keeps its id, and the token is bound to it, so the caller holds a lock on the
     * installation: nobody else makes its row between the look and the write.
     */
    public void upsert(UUID society, UUID member, UUID session, UUID installationId, Platform platform, String token, String tokenHash,
            String language, Instant now) {
        UUID id = jdbc.sql("select id from device_registration where society_id = :society and installation_id = :installation").param("society", society)
                .param("installation", installationId).query(UUID.class).optional().orElseGet(UUID::randomUUID);
        Sealed sealed = cipher.seal(PLACE, id, token);
        jdbc.sql("""
                insert into device_registration (id, society_id, member_id, session_id, installation_id, platform, provider, push_token_cipher, push_token_key,
                    push_token_hash, app_language, created_at, last_seen_at)
                values (:id, :society, :member, :session, :installation, :platform, :provider, :cipher, :key, :hash, :language, :now, :now)
                on conflict (society_id, installation_id) do update set
                    created_at = case when device_registration.member_id = excluded.member_id then device_registration.created_at
                                      else excluded.created_at end,
                    member_id = excluded.member_id, session_id = excluded.session_id, platform = excluded.platform,
                    provider = excluded.provider, push_token = null, push_token_cipher = excluded.push_token_cipher,
                    push_token_key = excluded.push_token_key, push_token_hash = excluded.push_token_hash,
                    app_language = excluded.app_language, last_seen_at = excluded.last_seen_at
                """).param("id", id).param("society", society).param("member", member).param("session", session)
                .param("installation", installationId).param("platform", platform.name()).param("provider", platform.provider().name())
                .param("cipher", sealed.bytes()).param("key", sealed.key()).param("hash", tokenHash).param("language", language).param("now", Timestamp.from(now)).update();
    }

    /** AC-7.7: keeps the newest {@code max} registrations of the member, removes the older ones; the number removed. */
    public int keepNewest(UUID member, int max) {
        return jdbc.sql("""
                delete from device_registration where id in (
                    select id from device_registration where member_id = :member order by created_at desc, id desc offset :max)
                """).param("member", member).param("max", max).update();
    }

    /** N12: the member's registration of this installation (none, or another person's: nothing happens). */
    public int deleteOwn(UUID member, UUID installationId) {
        return jdbc.sql("delete from device_registration where member_id = :member and installation_id = :installation")
                .param("member", member).param("installation", installationId).update();
    }

    /** AC-7.4: the registrations of sessions that ended (logout, log out everywhere, deactivation). */
    public int deleteOfSessions(Collection<UUID> sessionIds) {
        if (sessionIds.isEmpty()) {
            return 0;
        }
        return jdbc.sql("delete from device_registration where session_id in (:sessions)").param("sessions", sessionIds).update();
    }

    /** AC-7.5: a registration the provider says is no longer valid. */
    public int delete(UUID registrationId) {
        return jdbc.sql("delete from device_registration where id = :id").param("id", registrationId).update();
    }

    /** The member's phones that can get a push now (open session), oldest first. */
    public List<DeviceRegistration> ofMember(UUID member, Instant now) {
        return jdbc.sql("select " + TOKEN_COLUMNS + ", d.member_id, d.installation_id, d.platform, d.app_language from device_registration d "
                + "where d.member_id = :member and " + OPEN_SESSION + " order by d.created_at, d.id")
                .param("member", member).param("now", Timestamp.from(now))
                .query((rs, n) -> new DeviceRegistration(rs.getObject("id", UUID.class), rs.getObject("member_id", UUID.class),
                        rs.getObject("installation_id", UUID.class), Platform.valueOf(rs.getString("platform")), tokenOf(rowOf(rs)),
                        rs.getString("app_language")))
                .list();
    }

    /** Null when this server cannot read it: the phone gets nothing and keeps its row, until the right key is back or the app registers again. */
    private String tokenOf(Row row) {
        if (row.plain() != null) {
            return row.plain();
        }
        try {
            return cipher.open(PLACE, row.id(), row.sealed());
        } catch (UnreadableException e) {
            log.error("The push token of phone {} cannot be read: {}, key number {} (README, \"The data key\")", row.id(), e.reason(), row.sealed().key());
            return null;
        }
    }

    private static Row rowOf(ResultSet rs) throws SQLException {
        byte[] sealed = rs.getBytes("push_token_cipher");
        return new Row(rs.getObject("id", UUID.class), rs.getString("push_token_hash"), rs.getString("push_token"), sealed == null ? null : new Sealed(sealed, rs.getInt("push_token_key")));
    }

    /** B-044: which society has rows with which key, over all societies. Only caller: {@code PushTokenEncryption}. */
    public List<KeyInUse> keysInUse() {
        return jdbc.sql("select society_id, key_number, devices from hsp_rls.push_token_keys() order by 1, 2")
                .query((rs, n) -> new KeyInUse(rs.getObject(1, UUID.class), rs.getObject(2) == null ? null : rs.getInt(2), rs.getLong(3))).list();
    }

    /**
     * Writes the next rows after {@code after} with the current key; the caller commits each chunk. A row that cannot be read stays as it is. A row that a phone is
     * just registering anew is passed over, never waited for: so the two cannot block each other, and that row gets the current key from the registration.
     *
     * @param plainOnly only rows that are not encrypted yet; else also the ones with another key
     */
    public Chunk encryptNext(UUID after, boolean plainOnly, int most) {
        List<Row> rows = jdbc.sql("select " + TOKEN_COLUMNS + " from device_registration d where id > :after and (push_token is not null"
                + (plainOnly ? "" : " or push_token_key <> :current") + ") order by id limit :most for update skip locked")
                .params(plainOnly ? java.util.Map.of("after", after, "most", most) : java.util.Map.of("after", after, "most", most, "current", cipher.currentKey())).query((rs, n) -> rowOf(rs)).list();
        int changed = 0;
        int missing = 0;
        int wrong = 0;
        for (Row row : rows) {
            try {
                String token = row.plain() != null ? row.plain() : cipher.open(PLACE, row.id(), row.sealed());
                changed += replace(row, cipher.seal(PLACE, row.id(), token));
            } catch (UnreadableException e) {
                missing += e.reason() == Unreadable.KEY_MISSING ? 1 : 0;
                wrong += e.reason() == Unreadable.KEY_WRONG ? 1 : 0;
            }
        }
        return new Chunk(changed, missing, wrong, rows.isEmpty() ? null : rows.getLast().id());
    }

    /** Only when the row still holds what was read. The readable token is in no statement; its hash says the same. */
    private int replace(Row row, Sealed sealed) {
        boolean plain = row.plain() != null;
        var update = jdbc.sql("update device_registration set push_token = null, push_token_cipher = :cipher, push_token_key = :key where id = :id and "
                + (plain ? "push_token is not null and push_token_hash = :hash" : "push_token_cipher = :old"))
                .param("cipher", sealed.bytes()).param("key", sealed.key()).param("id", row.id());
        return (plain ? update.param("hash", row.hash()) : update.param("old", row.sealed().bytes())).update();
    }

    /** Whether one of the newest rows of the bound society with this key can be read; empty when it has no such row. */
    public Optional<Boolean> anyReadable(int key, int most) {
        List<Row> rows = jdbc.sql("select " + TOKEN_COLUMNS + " from device_registration d where push_token_key = :key order by last_seen_at desc limit :most")
                .param("key", key).param("most", most).query((rs, n) -> rowOf(rs)).list();
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.stream().anyMatch(this::opens));
    }

    private boolean opens(Row row) {
        try {
            cipher.open(PLACE, row.id(), row.sealed());
            return true;
        } catch (UnreadableException e) {
            return false;
        }
    }

    /** AC-7.6: whether the member has at least one phone that can get a push now. */
    public boolean hasDevice(UUID member, Instant now) {
        return Boolean.TRUE.equals(jdbc.sql("select exists (select 1 from device_registration d where d.member_id = :member and "
                + OPEN_SESSION + ")").param("member", member).param("now", Timestamp.from(now)).query(Boolean.class).single());
    }

    /** Number of the member's registrations (settings screen: count only). */
    public int count(UUID member) {
        Integer n = jdbc.sql("select count(*) from device_registration where member_id = :member").param("member", member)
                .query(Integer.class).single();
        return n == null ? 0 : n;
    }
}
