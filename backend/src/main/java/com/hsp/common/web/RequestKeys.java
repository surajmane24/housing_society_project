package com.hsp.common.web;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.HspException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * "The same form sent twice is saved once" (F-005 D-3, F-006 D-3): the {@code Idempotency-Key} header is a UUID made when the form opens, and
 * the hash says whether the same content came again. Used by every "save once" form (payments, one-time charges, expenses).
 */
public final class RequestKeys {

    /** The field name of a missing or wrong header in a validation error. */
    public static final String FIELD = "idempotencyKey";

    private static final SecureRandom RANDOM = new SecureRandom();

    private RequestKeys() {}

    /** @throws HspException {@code VALIDATION_FAILED} on {@link #FIELD} when the header is missing or not a UUID */
    public static UUID parse(String header) {
        if (header == null || header.isBlank()) {
            throw refused("validation.required");
        }
        try {
            return UUID.fromString(header.strip());
        } catch (IllegalArgumentException e) {
            throw refused("validation.invalid");
        }
    }

    private static HspException refused(String messageKey) {
        return new HspException(ErrorCode.VALIDATION_FAILED, "1 field(s) are invalid", List.of(new FieldViolation(FIELD, messageKey)), 1);
    }

    /** Takes the place of a hash whose text was taken away for good: it has the form of one, equals none, and says nothing (B-075). */
    public static String randomHash() {
        byte[] value = new byte[32];
        RANDOM.nextBytes(value);
        return HexFormat.of().formatHex(value);
    }

    /** SHA-256 (64 hex characters) of the parts, joined with U+001F; a null part counts as an empty text. Pass amounts as plain text. */
    public static String sha256(Object... parts) {
        String text = Arrays.stream(parts).map(v -> v == null ? "" : String.valueOf(v)).collect(Collectors.joining("\u001f"));
        return fileHash(text.getBytes(StandardCharsets.UTF_8));
    }

    /** SHA-256 (64 hex characters) of an uploaded file: the file to save must be the one that was looked at (ADR-010). */
    public static String fileHash(byte[] file) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(file));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
