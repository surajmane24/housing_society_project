package com.hsp.common.security;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.UUID;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Encrypts a value of a column so that somebody with the database alone cannot read it (B-044): AES-256-GCM of the JDK with a random nonce, so two equal texts
 * never look equal. The place (table and column) and the id of the row are bound in: a value copied to another row or column does not open, nor one that was changed.
 * The key is in the environment of the server only ({@link DataKeys}); beside each value stands the number of its key, so that the key can be changed.
 */
@Component
public class DataCipher {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    /** Nonce, cipher text and tag in one, and the number of the key. */
    public record Sealed(byte[] bytes, int key) {
        @Override
        public String toString() {
            return "Sealed[key " + key + "]";
        }
    }

    /** Why a value could not be read; it stays as it is. */
    public enum Unreadable {
        /** This server does not have the key with this number. */
        KEY_MISSING,
        /** The key with this number is another one, or the value was changed or copied from another row. */
        KEY_WRONG
    }

    /** Holds a reason only. */
    public static final class UnreadableException extends Exception {
        private final Unreadable reason;

        UnreadableException(Unreadable reason) {
            super(reason.name(), null, false, false);
            this.reason = reason;
        }

        public Unreadable reason() {
            return reason;
        }
    }

    private final DataKeys keys;
    private final SecureRandom random = new SecureRandom();

    @Autowired
    public DataCipher(@Value("${hsp.data-key.value:}") String key, @Value("${hsp.data-key.number:}") String number, @Value("${hsp.data-key.old:}") String old) {
        this(DataKeys.of(key, number, old));
    }

    public DataCipher(DataKeys keys) {
        this.keys = keys;
    }

    /** The number of the key that {@link #seal} uses. */
    public int currentKey() {
        return keys.current();
    }

    public boolean has(int key) {
        return keys.key(key) != null;
    }

    /** @param place table and column, always the same for one column */
    public Sealed seal(String place, UUID row, String text) {
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            byte[] sealed = cipher(Cipher.ENCRYPT_MODE, keys.key(keys.current()), nonce, place, row).doFinal(text.getBytes(StandardCharsets.UTF_8));
            return new Sealed(ByteBuffer.allocate(NONCE_BYTES + sealed.length).put(nonce).put(sealed).array(), keys.current());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("A value could not be encrypted (" + e.getClass().getSimpleName() + ")");
        }
    }

    public String open(String place, UUID row, Sealed sealed) throws UnreadableException {
        SecretKey key = keys.key(sealed.key());
        if (key == null) {
            throw new UnreadableException(Unreadable.KEY_MISSING);
        }
        if (sealed.bytes().length <= NONCE_BYTES + TAG_BITS / 8) {
            throw new UnreadableException(Unreadable.KEY_WRONG);
        }
        try {
            byte[] text = cipher(Cipher.DECRYPT_MODE, key, java.util.Arrays.copyOf(sealed.bytes(), NONCE_BYTES), place, row)
                    .doFinal(sealed.bytes(), NONCE_BYTES, sealed.bytes().length - NONCE_BYTES);
            return new String(text, StandardCharsets.UTF_8);
        } catch (AEADBadTagException e) {
            throw new UnreadableException(Unreadable.KEY_WRONG);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("A value could not be decrypted (" + e.getClass().getSimpleName() + ")");
        }
    }

    private static Cipher cipher(int mode, SecretKey key, byte[] nonce, String place, UUID row) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance(ALGORITHM);
        cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD((place + "|" + row).getBytes(StandardCharsets.UTF_8));
        return cipher;
    }
}
