package com.hsp.common.error;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.tenancy.DatabaseRefusal;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.InvalidDataAccessResourceUsageException;

/** F-024 AC-10.7 (D-10): a database refusal (SQLSTATE 42501) is found among the causes and its table is named; nothing else is taken for one. */
class GlobalExceptionHandlerRlsTest {

    @Test
    void aRefusalOfTheDatabaseIsFoundAmongTheCausesAndTheTableIsNamed() {
        SQLException policy = new SQLException("ERROR: new row violates row-level security policy for table \"flat\"", "42501");
        SQLException privilege = new SQLException("ERROR: permission denied for table society_member", "42501");
        assertThat(DatabaseRefusal.tableOf(new RuntimeException("wrapper", new InvalidDataAccessResourceUsageException("x", policy)))).contains("flat");
        assertThat(DatabaseRefusal.tableOf(privilege)).contains("society_member");
        assertThat(DatabaseRefusal.tableOf(new SQLException("ERROR: something else", "42501"))).contains("unknown");
    }

    @Test
    void otherErrorsAreNoRefusal() {
        assertThat(DatabaseRefusal.tableOf(new RuntimeException("boom", new SQLException("duplicate", "23505")))).isEmpty();
        assertThat(DatabaseRefusal.tableOf(new RuntimeException("no cause"))).isEmpty();
    }
}
