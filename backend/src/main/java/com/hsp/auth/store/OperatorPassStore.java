package com.hsp.auth.store;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The only class that touches {@code operator_pass} (V37, B-089, ADR-007). Keyed hashes only; time comes from the caller's Clock. */
@Component
public class OperatorPassStore {

    private final JdbcClient jdbc;

    public OperatorPassStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** True when the operator opened this number for this network address and the time is not over. */
    public boolean isOpen(String mobileHash, String addressHash, Instant now) {
        return Boolean.TRUE.equals(jdbc.sql("select exists (select 1 from operator_pass where mobile_hash = :mobile and address_hash = :address and expires_at > :now)")
                .param("mobile", mobileHash).param("address", addressHash).param("now", Timestamp.from(now)).query(Boolean.class).single());
    }

    public void insert(String mobileHash, String addressHash, UUID personId, Instant now, Instant expiresAt) {
        jdbc.sql("""
                insert into operator_pass (id, mobile_hash, address_hash, person_id, created_at, expires_at)
                values (:id, :mobile, :address, :person, :now, :expires)""")
                .param("id", UUID.randomUUID()).param("mobile", mobileHash).param("address", addressHash).param("person", personId)
                .param("now", Timestamp.from(now)).param("expires", Timestamp.from(expiresAt)).update();
    }

    /** Ends every pass of the number. */
    public int end(String mobileHash) {
        return jdbc.sql("delete from operator_pass where mobile_hash = :mobile").param("mobile", mobileHash).update();
    }

    public int forget(UUID personId) {
        return jdbc.sql("delete from operator_pass where person_id = :person").param("person", personId).update();
    }

    /** Deletes the passes that ended 24 hours ago; the age is fixed in the database function. */
    public int purge() {
        return jdbc.sql("select hsp_rls.purge_operator_passes()").query(Integer.class).single();
    }
}
