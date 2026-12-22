package com.hsp.notification.email;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Properties;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;

/**
 * Slice E, T-E0b, SEC-4 (Manager ruling B4 b): both strict profiles require STARTTLS (no plain-text fallback that would show the SMTP
 * login and every mail) and check the server name of the certificate. Only {@code MAIL_SMTP_STARTTLS_REQUIRED} may switch the first
 * off on purpose; the second is fixed.
 */
class StrictMailProfilesTest {

    private static Properties profile(String name) {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application-" + name + ".yml"));
        return yaml.getObject();
    }

    @ParameterizedTest
    @ValueSource(strings = {"prod", "staging"})
    void starttlsIsRequiredAndTheServerNameIsChecked(String name) {
        Properties p = profile(name);
        assertThat(p.getProperty("spring.mail.properties[mail.smtp.starttls.required]")).isEqualTo("${MAIL_SMTP_STARTTLS_REQUIRED:true}");
        assertThat(p.get("spring.mail.properties[mail.smtp.ssl.checkserveridentity]")).hasToString("true");
        assertThat(p.getProperty("spring.mail.properties[mail.smtp.starttls.enable]")).isEqualTo("${MAIL_SMTP_STARTTLS:true}");
    }
}
