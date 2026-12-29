package com.hsp.common.security;

import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/**
 * The keys of {@link DataCipher} from the environment: {@code HSP_DATA_KEY} (32 bytes in base64) with its number {@code HSP_DATA_KEY_ID}, and while the key is being
 * changed the former ones in {@code HSP_DATA_KEY_OLD} ({@code number:key}, separated by commas). No message and no {@code toString} holds a key.
 */
public final class DataKeys {

    public static final int KEY_BYTES = 32;
    private static final int LARGEST_NUMBER = Short.MAX_VALUE;

    private final int current;
    private final Map<Integer, SecretKey> keys;

    private DataKeys(int current, Map<Integer, SecretKey> keys) {
        this.current = current;
        this.keys = Map.copyOf(keys);
    }

    /** @throws IllegalArgumentException with the problems, without a value */
    public static DataKeys of(String key, String number, String old) {
        List<String> problems = new ArrayList<>();
        DataKeys read = read(key, number, old, problems);
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException(String.join("; ", problems));
        }
        return read;
    }

    /** What is wrong with the three settings, each with the name of its variable and never with a value. Empty: they can be used. */
    public static List<String> problems(String key, String number, String old) {
        List<String> problems = new ArrayList<>();
        read(key, number, old, problems);
        return problems;
    }

    /** The bytes of a key, or null when the text is none. */
    public static byte[] bytesOf(String key) {
        try {
            byte[] bytes = key == null ? new byte[0] : Base64.getDecoder().decode(key.trim());
            return bytes.length == KEY_BYTES ? bytes : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static DataKeys read(String key, String number, String old, List<String> problems) {
        Map<Integer, SecretKey> keys = new LinkedHashMap<>();
        Integer current = number == null || number.isBlank() ? Integer.valueOf(1) : numberOf(number);
        if (current == null) {
            problems.add("HSP_DATA_KEY_ID must be a whole number between 1 and " + LARGEST_NUMBER);
        }
        if (key == null || key.isBlank()) {
            problems.add("HSP_DATA_KEY is required");
        } else if (bytesOf(key) == null) {
            problems.add("HSP_DATA_KEY must be exactly " + KEY_BYTES + " bytes in base64 (openssl rand -base64 32)");
        } else if (current != null) {
            keys.put(current, keyOf(key));
        }
        for (String entry : old == null || old.isBlank() ? new String[0] : old.split(",")) {
            int colon = entry.indexOf(':');
            Integer n = colon < 0 ? null : numberOf(entry.substring(0, colon));
            byte[] bytes = colon < 0 ? null : bytesOf(entry.substring(colon + 1));
            if (n == null || bytes == null) {
                problems.add("HSP_DATA_KEY_OLD must be a list of number:key, separated by commas; every key is " + KEY_BYTES + " bytes in base64");
                break;
            }
            if (keys.putIfAbsent(n, new SecretKeySpec(bytes, "AES")) != null) {
                problems.add("HSP_DATA_KEY_OLD has the number " + n + " a second time, or it is the one of HSP_DATA_KEY_ID; a new key needs a new number");
                break;
            }
        }
        return problems.isEmpty() ? new DataKeys(current, keys) : null;
    }

    private static SecretKey keyOf(String key) {
        return new SecretKeySpec(bytesOf(key), "AES");
    }

    private static Integer numberOf(String text) {
        try {
            int n = Integer.parseInt(text.trim());
            return n >= 1 && n <= LARGEST_NUMBER ? n : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The number of the key that new values are written with. */
    int current() {
        return current;
    }

    /** Null: this server does not have it. */
    SecretKey key(int number) {
        return keys.get(number);
    }

    @Override
    public String toString() {
        return "DataKeys" + keys.keySet() + " current " + current;
    }
}
