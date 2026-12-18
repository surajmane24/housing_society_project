package com.hsp.society.store;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Inserts the very first society by direct SQL with an id chosen by the caller (design 5.6): Hibernate fixes the
 * society of a transaction when it starts, and the member of the first admin needs the society row (foreign key) and
 * the society id in the context. On the approved list of direct SQL (ADR-007).
 */
@Component
public class SocietyStore {

    private final JdbcClient jdbc;

    public SocietyStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Any society, including none deleted? Deleted societies count too: the set-up runs on an empty system only. */
    public boolean anyExists() {
        // F-024: a row-level security policy shows the society only its own row, so the question goes through the narrow function
        return Boolean.TRUE.equals(jdbc.sql("select hsp_rls.any_society_exists()").query(Boolean.class).single());
    }

    public void insert(UUID id, String name, Instant now, String actor) {
        jdbc.sql("""
                insert into society (id, created_at, created_by, updated_at, updated_by, version, name)
                values (:id, :now, :actor, :now, :actor, 0, :name)
                """)
                .param("id", id).param("now", Timestamp.from(now)).param("actor", actor).param("name", name).update();
    }
}
