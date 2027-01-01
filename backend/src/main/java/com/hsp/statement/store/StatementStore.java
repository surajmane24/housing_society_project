package com.hsp.statement.store;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** The direct SQL of the statement module (ADR-007 list): one narrow function, nothing else. */
@Component
public class StatementStore {

    private final JdbcClient jdbc;

    public StatementStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Empties the texts of lines 12 months after the upload and of deleted statements, and forgets payers that were not used for 24 months or whose flat is gone, in
     * all societies (D-14). The ages are fixed in the database function. Safe to run twice.
     *
     * @return changed rows
     */
    @Transactional
    public int purge() {
        return jdbc.sql("select hsp_rls.purge_statement_texts()").query(Integer.class).single();
    }
}
