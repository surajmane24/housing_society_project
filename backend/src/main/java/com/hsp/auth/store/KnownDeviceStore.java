package com.hsp.auth.store;

import com.hsp.auth.dto.ClientType;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The only class that touches {@code known_device} (V33, ADR-007). Keyed hashes only; time comes from the caller's Clock. */
@Component
public class KnownDeviceStore {

    private final JdbcClient jdbc;

    public KnownDeviceStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** True when somebody logged in with this number after the moment on the device with one of these marks. */
    public boolean isKnown(List<String> markHashes, String mobileHash, Instant after) {
        return Boolean.TRUE.equals(jdbc.sql("select exists (select 1 from known_device where mark_hash in (:marks) and mobile_hash = :mobile and last_login_at > :after)")
                .param("marks", markHashes).param("mobile", mobileHash).param("after", Timestamp.from(after)).query(Boolean.class).single());
    }

    /** Of these marks the ones that are still known: the hash of the mark and the hash of the number it belongs to. */
    public Map<String, String> numbersOf(List<String> markHashes, Instant after) {
        Map<String, String> found = new HashMap<>();
        jdbc.sql("select mark_hash, mobile_hash from known_device where mark_hash in (:marks) and last_login_at > :after")
                .param("marks", markHashes).param("after", Timestamp.from(after)).query(rs -> {
                    found.put(rs.getString(1), rs.getString(2));
                });
        return found;
    }

    /** The same person logged in with the same number again on a device that is still known: it is known from now on again. False when it is not. */
    public boolean refresh(String markHash, String mobileHash, UUID personId, Instant after, Instant now) {
        return jdbc.sql("""
                update known_device set last_login_at = :now
                 where mark_hash = :mark and mobile_hash = :mobile and person_id = :person and last_login_at > :after""")
                .param("now", Timestamp.from(now)).param("mark", markHash).param("mobile", mobileHash).param("person", personId)
                .param("after", Timestamp.from(after)).update() == 1;
    }

    public void insert(String markHash, String mobileHash, UUID personId, ClientType client, Instant now) {
        jdbc.sql("""
                insert into known_device (id, mark_hash, mobile_hash, person_id, client, created_at, last_login_at)
                values (:id, :mark, :mobile, :person, :client, :now, :now)""")
                .param("id", UUID.randomUUID()).param("mark", markHash).param("mobile", mobileHash).param("person", personId)
                .param("client", client.name()).param("now", Timestamp.from(now)).update();
    }

    /** Keeps the devices of the person that were used last. */
    public void keepNewest(UUID personId, int most) {
        jdbc.sql("""
                delete from known_device where person_id = :person and id not in
                 (select id from known_device where person_id = :person order by last_login_at desc, created_at desc limit :most)""")
                .param("person", personId).param("most", most).update();
    }

    public int forget(UUID personId) {
        return jdbc.sql("delete from known_device where person_id = :person").param("person", personId).update();
    }

    /** Deletes the devices nobody logged in on for 90 days; the age is fixed in the database function. */
    public int purge() {
        return jdbc.sql("select hsp_rls.purge_known_devices()").query(Integer.class).single();
    }
}
