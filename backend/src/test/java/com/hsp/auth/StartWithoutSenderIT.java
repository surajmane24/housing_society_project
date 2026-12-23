package com.hsp.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.HspApplication;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestDatabase;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;

/**
 * AC-8.3 (FR-6): started with the real prod profile and no sender that reaches real phones, the server stops and shows the
 * clear text of {@code LoginCodeSenderGuard}, not a technical "required a bean of type LoginCodeSender" message.
 */
class StartWithoutSenderIT extends AbstractIntegrationTest {

    @Test
    void theProdProfileWithoutASenderStopsWithTheTextOfTheSenderGuard() {
        SpringApplication app = new SpringApplication(HspApplication.class);
        assertThatThrownBy(() -> app.run("--spring.profiles.active=prod", "--server.port=-1",
                "--DB_URL=" + POSTGRES.getJdbcUrl(), "--DB_USERNAME=" + TestDatabase.APP_USER, "--DB_PASSWORD=" + TestDatabase.APP_PASSWORD,
                "--DB_OWNER_USERNAME=" + POSTGRES.getUsername(), "--DB_OWNER_PASSWORD=" + POSTGRES.getPassword(),
                "--HSP_CORS_ALLOWED_ORIGINS=https://app.example", "--HSP_WEB_APP_URL=https://app.example",
                "--HSP_JWT_SECRET=prod-like-jwt-secret-for-tests-0123456789abcdef",
                "--HSP_AUTH_HASH_KEY=prod-like-hash-key-for-tests-0123456789abcdef",
                "--HSP_CODE_DELIVERY=sms",
                // F-007: valid storage settings for the guard; the start stops before the storage is asked
                "--S3_ENDPOINT=https://storage.example", "--S3_REGION=ap-south-1", "--S3_BUCKET=hsp-prod-like", "--S3_ACCESS_KEY=prod-like-access",
                "--S3_SECRET_KEY=prod-like-secret-for-tests",
                "--hsp.test.real-mail-sender=true",
                "--logging.structured.format.console=", "--logging.pattern.level=%5p [%X{requestId:-}]",
                "--spring.flyway.locations=classpath:db/migration,classpath:db/testmigration"))
                .satisfies(e -> {
                    String all = stackText(e);
                    assertThat(all).contains("There is no login code sender that reaches real phones");
                    assertThat(all).doesNotContain("required a bean of type");
                });
    }

    private static String stackText(Throwable e) {
        StringBuilder text = new StringBuilder();
        for (Throwable t = e; t != null; t = t.getCause()) {
            text.append(t.getMessage()).append('\n');
        }
        return text.toString();
    }
}
