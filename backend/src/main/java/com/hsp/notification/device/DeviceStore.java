package com.hsp.notification.device;

import com.hsp.notification.device.DeviceRegistration.Platform;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * The direct SQL of {@code device_registration} (ADR-007 amendment 2026-12-21: not a JPA entity, rows are really deleted on logout,
 * AC-7.4). Every statement runs in the caller's transaction, bound to its society (row-level security), except
 * {@link #releaseTokenElsewhere}, the narrow function {@code release_push_token} (ADR-012 amendment; only caller
 * {@code DeviceRegistrationService}). A registration counts only while its login session is open and not past its end, so a phone
 * whose session ended in another way (renewal refused, another society) gets nothing either.
 */
@Component
public class DeviceStore {

    private static final String OPEN_SESSION = """
            exists (select 1 from login_session s where s.id = d.session_id and s.ended_at is null and s.expires_at > :now)""";

    private final JdbcClient jdbc;

    public DeviceStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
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
     * {@code created_at} is new, for the limit of 10).
     */
    public void upsert(UUID id, UUID society, UUID member, UUID session, UUID installationId, Platform platform, String token, String tokenHash,
            String language, Instant now) {
        jdbc.sql("""
                insert into device_registration (id, society_id, member_id, session_id, installation_id, platform, provider, push_token,
                    push_token_hash, app_language, created_at, last_seen_at)
                values (:id, :society, :member, :session, :installation, :platform, :provider, :token, :hash, :language, :now, :now)
                on conflict (society_id, installation_id) do update set
                    created_at = case when device_registration.member_id = excluded.member_id then device_registration.created_at
                                      else excluded.created_at end,
                    member_id = excluded.member_id, session_id = excluded.session_id, platform = excluded.platform,
                    provider = excluded.provider, push_token = excluded.push_token, push_token_hash = excluded.push_token_hash,
                    app_language = excluded.app_language, last_seen_at = excluded.last_seen_at
                """).param("id", id).param("society", society).param("member", member).param("session", session)
                .param("installation", installationId).param("platform", platform.name()).param("provider", platform.provider().name())
                .param("token", token).param("hash", tokenHash).param("language", language).param("now", Timestamp.from(now)).update();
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
        return jdbc.sql("select d.id, d.member_id, d.installation_id, d.platform, d.push_token, d.app_language from device_registration d "
                + "where d.member_id = :member and " + OPEN_SESSION + " order by d.created_at, d.id")
                .param("member", member).param("now", Timestamp.from(now))
                .query((rs, n) -> new DeviceRegistration(rs.getObject("id", UUID.class), rs.getObject("member_id", UUID.class),
                        rs.getObject("installation_id", UUID.class), Platform.valueOf(rs.getString("platform")), rs.getString("push_token"),
                        rs.getString("app_language")))
                .list();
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
