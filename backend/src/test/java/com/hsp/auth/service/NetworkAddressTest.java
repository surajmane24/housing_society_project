package com.hsp.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** B-089: the network address the operator types. */
class NetworkAddressTest {

    @ParameterizedTest
    @CsvSource({"203.0.113.7,203.0.*.*", "' 203.0.113.7 ',203.0.*.*", "::ffff:203.0.113.7,203.0.*.*", "127.0.0.1,127.0.*.*", "2001:db8:1:2:3:4:5:6,2001:db8:*", "2001:DB8::1,2001:db8:*"})
    void oneAddressInDigits(String typed, String masked) {
        NetworkAddress address = NetworkAddress.parse(typed).orElseThrow();
        assertThat(address.masked()).isEqualTo(masked);
        assertThat(address).hasToString(masked);
        assertThat(HmacHasher.addressKey(address.value())).as("counted like the address of a caller").isEqualTo(HmacHasher.addressKey(typed.strip())).isNotEqualTo("unknown");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "203.0.113", "203.0.113.256", "203.0.113.07", "1e2.0.0.1", "-1.0.0.1", "203.0.113.7/32", "203.0.113.7:443", "203.0.113.7,203.0.113.8", "203.0.113.*",
            "localhost", "example.in", "0.0.0.0", "::", "255.255.255.255", "224.0.0.1", "ff02::1", "2001:db8::/64", "2001:db8", "1:2", "[2001:db8::1]", "fe80::1%eth0", "203.0.113.7\u202e",
            "\u0968\u0966\u0969.0.113.7", "3405803783", "<b>203.0.113.7</b>"})
    void anythingElseIsRefused(String typed) {
        assertThat(NetworkAddress.parse(typed)).isEmpty();
    }

    /** IPv6 counts as its /64 network, as for every limit (HmacHasher). */
    @Test
    void anIpv6AddressStandsForItsNetwork() {
        assertThat(HmacHasher.addressKey(NetworkAddress.parse("2001:db8:1:2::9").orElseThrow().value())).isEqualTo(HmacHasher.addressKey("2001:db8:1:2:aaaa::1"));
    }
}
