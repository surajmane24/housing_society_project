package com.hsp.people;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.contact.MobileNumber;
import com.hsp.people.entity.Person;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** AC-6.5: a changed e-mail address is not confirmed any more; the same address (letters, spaces) keeps its state. */
class PersonEmailTest {

    private static Person confirmed(String address) {
        Person p = new Person("Asha Patil", MobileNumber.of("+919876543210"));
        p.setEmail(address);
        p.confirmEmail(Instant.parse("2026-12-21T10:00:00Z"));
        return p;
    }

    @Test
    void aDifferentAddressClearsTheConfirmation() {
        Person p = confirmed("asha@example.com");
        p.setEmail("asha2@example.com");
        assertThat(p.getEmailConfirmedAt()).isNull();
        Person removed = confirmed("asha@example.com");
        removed.setEmail(null);
        assertThat(removed.getEmailConfirmedAt()).isNull();
        assertThat(removed.getEmail()).isNull();
    }

    @Test
    void theSameAddressInOtherLettersOrWithSpacesKeepsIt() {
        Person p = confirmed("asha@example.com");
        p.setEmail("ASHA@Example.COM");
        assertThat(p.getEmailConfirmedAt()).isNotNull();
        p.setEmail("  asha@example.com  ");
        assertThat(p.getEmailConfirmedAt()).isNotNull();
    }

    @Test
    void aNewPersonAndAFirstAddressAreNotConfirmed() {
        Person p = new Person("Asha Patil", MobileNumber.of("+919876543210"));
        p.setEmail("asha@example.com");
        assertThat(p.getEmailConfirmedAt()).isNull();
        p.setEmail("asha@example.com");
        assertThat(p.getEmailConfirmedAt()).isNull();
    }

    @Test
    void withoutAnAddressThereIsNothingToConfirm() {
        Person p = new Person("Asha Patil", MobileNumber.of("+919876543210"));
        assertThatThrownBy(() -> p.confirmEmail(Instant.now())).isInstanceOf(IllegalStateException.class);
        p.setEmail("   ");
        assertThatThrownBy(() -> p.confirmEmail(Instant.now())).isInstanceOf(IllegalStateException.class);
    }
}
