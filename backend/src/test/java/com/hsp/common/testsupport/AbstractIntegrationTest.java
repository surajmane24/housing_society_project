package com.hsp.common.testsupport;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Base class of every integration test: the full application on a real PostgreSQL 16 (Testcontainers, AC-3.3).
 * One container is shared by all test classes of the run (started once, removed by Ryuk at JVM exit).
 * Never use H2: the SQL, Flyway and Hibernate must run against the production database engine.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@AutoConfigureMockMvc
public abstract class AbstractIntegrationTest {

    /** Two users (F-024): the container user is the table owner, `hsp_app` is the application role (see {@link TestDatabase}). */
    protected static final PostgreSQLContainer POSTGRES = TestDatabase.newContainer();

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void databaseUsers(DynamicPropertyRegistry registry) {
        TestDatabase.register(registry, POSTGRES);
        TestStorage.register(registry);
    }
}
