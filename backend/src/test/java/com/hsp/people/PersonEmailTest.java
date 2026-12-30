package com.hsp.people;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MobileNumber;
import com.hsp.people.entity.Person;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** F-010 AC-6.5: a changed e-mail address is not confirmed any more; the same address (letters, spaces) keeps its state. F-025 BR-2, BR-10: there is always one. */
class PersonEmailTest {

    private static Person person(String address) {
        return new Person("Asha Patil", MobileNumber.of("+919876543210"), EmailAddress.of(address));
    }

    private static Person confirmed(String address) {
        Person p = person(address);
        p.confirmEmail(Instant.parse("2026-12-21T10:00:00Z"));
        return p;
    }

    @Test
    void aDifferentAddressClearsTheConfirmation() {
        Person p = confirmed("asha@example.com");
        p.setEmail(EmailAddress.of("asha2@example.com"));
        assertThat(p.getEmailConfirmedAt()).isNull();
        assertThat(p.getEmail()).isEqualTo("asha2@example.com");
    }

    @Test
    void theSameAddressInOtherLettersOrWithSpacesKeepsIt() {
        Person p = confirmed("asha@example.com");
        p.setEmail(EmailAddress.of("ASHA@Example.COM"));
        assertThat(p.getEmailConfirmedAt()).isNotNull();
        assertThat(p.getEmail()).as("stored as typed").isEqualTo("ASHA@Example.COM");
        p.setEmail(EmailAddress.of("  asha@example.com  "));
        assertThat(p.getEmailConfirmedAt()).isNotNull();
    }

    @Test
    void aNewPersonIsNotConfirmed() {
        Person p = person("asha@example.com");
        assertThat(p.getEmailConfirmedAt()).isNull();
        p.setEmail(EmailAddress.of("asha@example.com"));
        assertThat(p.getEmailConfirmedAt()).isNull();
    }

    @Test
    void anAddressIsNeverMissingAndNeverRemoved() {
        assertThatThrownBy(() -> new Person("Asha Patil", MobileNumber.of("+919876543210"), null)).isInstanceOf(NullPointerException.class);
        Person p = confirmed("asha@example.com");
        assertThatThrownBy(() -> p.setEmail(null)).isInstanceOf(NullPointerException.class);
        assertThat(p.getEmail()).isEqualTo("asha@example.com");
        assertThat(p.getEmailConfirmedAt()).isNotNull();
    }

    /** US-7: a person from before F-025, as V31 marks him. His first address ends the mark; without one there is nothing to confirm. */
    @Test
    void theFirstAddressOfAPersonFromBeforeEndsTheMark() {
        Person p = person("asha@example.com");
        ReflectionTestUtils.setField(p, "email", null);
        ReflectionTestUtils.setField(p, "emailExempt", true);
        assertThatThrownBy(() -> p.confirmEmail(Instant.now())).isInstanceOf(IllegalStateException.class);
        p.setEmail(EmailAddress.of("asha@example.com"));
        assertThat(p.isEmailExempt()).isFalse();
        assertThat(p.getEmailConfirmedAt()).isNull();
    }
}
