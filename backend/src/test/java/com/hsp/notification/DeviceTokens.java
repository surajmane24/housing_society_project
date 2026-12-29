package com.hsp.notification;

import com.hsp.auth.service.HmacHasher;
import com.hsp.common.security.DataCipher;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** TEST ONLY: finds and reads a stored push token (B-044), written down a second time on purpose: a change of the format would make the tokens of a server unreadable. */
@Component
public class DeviceTokens {

    private final HmacHasher hasher;
    private final DataCipher cipher;

    DeviceTokens(HmacHasher hasher, DataCipher cipher) {
        this.hasher = hasher;
        this.cipher = cipher;
    }

    public String hash(String token) {
        return hasher.hash("push-token|" + token);
    }

    /** @param row with id, push_token_cipher and push_token_key */
    public String read(Map<String, Object> row) {
        return read(cipher, row);
    }

    public static String read(DataCipher cipher, Map<String, Object> row) {
        try {
            return cipher.open("device_registration.push_token", (UUID) row.get("id"),
                    new DataCipher.Sealed((byte[]) row.get("push_token_cipher"), ((Number) row.get("push_token_key")).intValue()));
        } catch (DataCipher.UnreadableException e) {
            throw new AssertionError(e.reason().name());
        }
    }
}
