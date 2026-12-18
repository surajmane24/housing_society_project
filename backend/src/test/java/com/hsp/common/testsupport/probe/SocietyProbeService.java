package com.hsp.common.testsupport.probe;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Test classpath only (F-024): a {@code @Transactional} service whose FIRST statement asks the database for the society of its transaction. */
@Service
public class SocietyProbeService {

    private final JdbcClient jdbc;

    public SocietyProbeService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public UUID societyOfTheTransaction() {
        return jdbc.sql("select hsp_rls.current_society()").query(UUID.class).optional().orElse(null);
    }

    @Transactional(readOnly = true)
    public UUID societyOfAReadOnlyTransaction() {
        return jdbc.sql("select hsp_rls.current_society()").query(UUID.class).optional().orElse(null);
    }
}
