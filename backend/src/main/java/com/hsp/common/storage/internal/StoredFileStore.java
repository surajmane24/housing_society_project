package com.hsp.common.storage.internal;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * The only cross-society read of the file store (ADR-012 X-10, F-007 design 8.2): the ids of the societies that have files to delete,
 * through the narrow database function; nothing about a file. Only {@code FilePurgeJob} calls it. On the list of direct SQL (ADR-007).
 */
@Component
public class StoredFileStore {

    private final JdbcClient jdbc;

    public StoredFileStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** @param pendingBefore an unattached file uploaded before this moment counts as abandoned; the database refuses less than an hour ago */
    public List<UUID> societiesWithWork(Instant pendingBefore) {
        return jdbc.sql("select s from hsp_rls.societies_with_file_work(:before) s")
                .param("before", OffsetDateTime.ofInstant(pendingBefore, ZoneOffset.UTC)).query(UUID.class).list();
    }
}
