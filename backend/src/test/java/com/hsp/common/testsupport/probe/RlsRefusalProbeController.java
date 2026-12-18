package com.hsp.common.testsupport.probe;

import com.hsp.common.security.CurrentUser;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Test classpath only (F-024 AC-10.7): an endpoint whose statement the database refuses, so the answer of the API to a policy
 * refusal can be seen. It tries to insert a {@code test_record} of ANOTHER society inside the transaction of the caller.
 */
@RestController
@RequestMapping("/api/v1/_probe")
public class RlsRefusalProbeController {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public RlsRefusalProbeController(JdbcTemplate jdbc, TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.tx = tx;
    }

    @GetMapping("/rls-refusal")
    @PreAuthorize("hasAuthority('PROFILE_OWN')")
    public String refuse() {
        CurrentUser.require();
        tx.executeWithoutResult(s -> jdbc.update("""
                insert into test_record (id, society_id, created_at, created_by, updated_at, updated_by, version, name, amount)
                values (?, ?, now(), 'probe', now(), 'probe', 0, 'refused', 1.00)
                """, UUID.randomUUID(), UUID.randomUUID()));
        return "not reached";
    }
}
