package com.hsp.auth.service;

import com.hsp.auth.config.HspAuthProperties;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * HMAC-SHA256 with {@code HSP_AUTH_HASH_KEY}: numbers and addresses of strangers are stored only as such a hash, never
 * in clear (design section 4). Also the SHA-256 of renewal tokens, and the constant-time compare.
 */
@Component
public class HmacHasher {

    private final SecretKeySpec key;

    public HmacHasher(HspAuthProperties props) {
        this.key = new SecretKeySpec(props.hashKey().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    /** 64 hex characters. */
    public String hash(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }

    /** Plain SHA-256 (hex) for the high-entropy renewal token, which needs no key. */
    public static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    public static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * The key of a caller address for the limits. IPv6 addresses are cut to the /64 network, because one home or phone
     * has a whole /64 and could otherwise switch addresses at will. IPv4 stays as it is.
     */
    public static String addressKey(String remoteAddress) {
        if (remoteAddress == null || remoteAddress.isBlank()) {
            return "unknown";
        }
        try {
            byte[] bytes = InetAddress.getByName(remoteAddress).getAddress();
            if (bytes.length == 16) {
                return HexFormat.of().formatHex(bytes, 0, 8) + "/64";
            }
            return InetAddress.getByAddress(bytes).getHostAddress();
        } catch (UnknownHostException e) {
            return "unknown";
        }
    }
}
