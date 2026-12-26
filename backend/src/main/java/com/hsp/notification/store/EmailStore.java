package com.hsp.notification.store;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Direct SQL of the e-mail Channel (ADR-007 amendment, design 4.1): the masked address of a Delivery. On the approved list of
 * direct SQL. The daily counters are in {@code MailBudgetStore} (F-025).
 */
@Component
public class EmailStore {

    private final JdbcClient jdbc;

    public EmailStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The masked form of the address of a Delivery (for the log, AC-18.3); needs the society bound (inside a transaction). */
    public void setAddressMasked(UUID deliveryId, String masked) {
        jdbc.sql("update delivery set address_masked = :masked where id = :id and deleted_at is null")
                .param("masked", masked).param("id", deliveryId).update();
    }
}
