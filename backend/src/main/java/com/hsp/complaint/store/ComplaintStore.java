package com.hsp.complaint.store;

import com.hsp.common.tenancy.SocietyContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The direct SQL of the complaint module (ADR-007 list): the counter is no entity, because its row must be locked and raised in one statement. */
@Component
public class ComplaintStore {

    private final JdbcClient jdbc;

    public ComplaintStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * The next complaint number of the society, from 1. Other complaints of the society wait here until this transaction ends, so take it as late as possible; a
     * rolled back transaction gives its number back.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public long nextNumber() {
        return jdbc.sql("""
                insert into complaint_counter (society_id, last_number) values (:society, 1)
                on conflict (society_id) do update set last_number = complaint_counter.last_number + 1
                returning last_number""").param("society", SocietyContext.require()).query(Long.class).single();
    }
}
