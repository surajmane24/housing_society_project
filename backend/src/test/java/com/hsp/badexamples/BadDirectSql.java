package com.hsp.badexamples;

import com.hsp.common.tenancy.SocietyContext;
import jakarta.persistence.EntityManager;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/** Direct SQL, native query and the platform society, all outside the approved list. */
public class BadDirectSql {
    private JdbcTemplate jdbc;
    private EntityManager em;

    void run() {
        em.createNativeQuery("select 1");
        UUID platform = SocietyContext.PLATFORM;
    }
}
