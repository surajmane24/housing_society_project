package com.hsp.auth.service;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Optional;
import java.util.regex.Pattern;

/** One network address that a person typed, in digits (B-089). A name is never looked up. {@link #toString()} is masked on purpose. */
public final class NetworkAddress {

    private static final String PART = "(25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])";
    private static final Pattern IPV4 = Pattern.compile(PART + "(\\." + PART + "){3}");
    /** Only a filter: with a colon in it {@link InetAddress} reads digits or refuses, it asks no name server. */
    private static final Pattern IPV6 = Pattern.compile("(?=.*:)[0-9a-fA-F:.]{2,45}");

    private final String value;
    private final boolean ipv4;

    private NetworkAddress(String value, boolean ipv4) {
        this.value = value;
        this.ipv4 = ipv4;
    }

    /** Empty for everything that is not the address of one computer: a network, a list, a port, a name, a group address, all zeros. */
    public static Optional<NetworkAddress> parse(String input) {
        String s = input == null ? "" : input.strip();
        if (!IPV4.matcher(s).matches() && !IPV6.matcher(s).matches()) {
            return Optional.empty();
        }
        try {
            InetAddress address = InetAddress.getByName(s);
            boolean one = !address.isAnyLocalAddress() && !address.isMulticastAddress() && !address.getHostAddress().equals("255.255.255.255");
            return one ? Optional.of(new NetworkAddress(address.getHostAddress(), address.getAddress().length == 4)) : Optional.empty();
        } catch (UnknownHostException e) {
            return Optional.empty();
        }
    }

    String value() {
        return value;
    }

    /** {@code 203.0.*.*} or {@code 2001:db8:*}. */
    public String masked() {
        String[] parts = value.split(ipv4 ? "\\." : ":");
        return ipv4 ? parts[0] + "." + parts[1] + ".*.*" : parts[0] + ":" + parts[1] + ":*";
    }

    @Override
    public String toString() {
        return masked();
    }
}
