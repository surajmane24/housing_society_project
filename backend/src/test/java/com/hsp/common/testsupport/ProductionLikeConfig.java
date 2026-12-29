package com.hsp.common.testsupport;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

/**
 * Starts the application with the real {@code prod} profile and nothing else. The set of values is the same in
 * every class that uses it, so they all share one application context. The start-up guard (ADR-007) is active:
 * the secrets are test values of the right length, and the mail settings are those of a real
 * server with an invented host (F-025 AC-13.1). The recording sender of {@code src/test} still replaces the real one, so no code mail leaves.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@ActiveProfiles(profiles = "prod", inheritProfiles = false)
@TestPropertySource(properties = {
    "DB_URL=jdbc:postgresql://unused:5432/unused", "DB_USERNAME=unused", "DB_PASSWORD=unused",
    // B-030: a server has no owner password; what the guard sees, TestDatabase replaces it afterwards
    "HSP_DB_BINDING_KEY=prod-like-binding-key-for-tests-0123456789abcdef",
    "HSP_CORS_ALLOWED_ORIGINS=https://app.example",
    "HSP_WEB_APP_URL=https://app.example",
    "HSP_JWT_SECRET=prod-like-jwt-secret-for-tests-0123456789abcdef",
    "HSP_AUTH_HASH_KEY=prod-like-hash-key-for-tests-0123456789abcdef",
    // B-044: another number than the test profile, whose rows are in the same database
    "HSP_DATA_KEY=cHJvZC1saWtlLQAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=", "HSP_DATA_KEY_ID=2", "hsp.notification.token-step-enabled=false",
    "HSP_CODE_DELIVERY=email", "HSP_MAIL_ENABLED=true", "HSP_MAIL_FROM=no-reply@example.in", "MAIL_HOST=smtp.example.in", "MAIL_USERNAME=prod-like-mail-user",
    "MAIL_PASSWORD=prod-like-mail-password",
    // F-007: what the guard sees; the test storage of TestStorage replaces the address and the keys afterwards
    "S3_ENDPOINT=https://storage.example", "S3_REGION=ap-south-1", "S3_BUCKET=hsp-prod-like", "S3_ACCESS_KEY=prod-like-access",
    "S3_SECRET_KEY=prod-like-secret-for-tests",
    // B-065: nothing answers there, so PDFs are refused in these classes; the start works without the scan service
    "HSP_SCAN_HOST=127.0.0.1", "HSP_SCAN_PORT=1",
    // Logging is global to the JVM: keep the plain test log format so log-reading tests in other classes do not depend on the run order
    "logging.structured.format.console=", "logging.pattern.level=%5p [%X{requestId:-}]",
    // the shared test database already holds the test-only migration
    "spring.flyway.locations=classpath:db/migration,classpath:db/testmigration",
    // F-010: this cached context shares the database with the test-profile classes; its notification worker would take their
    // requests (it does not know the test-only types) and fail them. The test-profile classes run the worker by hand.
    "hsp.notification.worker-enabled=false", "hsp.notification.cleanup-enabled=false",
    // F-009: the same for the complaint clock
    "hsp.complaint.clock-enabled=false"})
public @interface ProductionLikeConfig {}
