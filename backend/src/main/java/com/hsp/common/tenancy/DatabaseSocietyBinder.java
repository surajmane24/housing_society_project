package com.hsp.common.tenancy;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Binds the society of {@link SocietyContext} to the database transaction (ADR-012 D-5, D-6): the second guard of society
 * isolation. The call {@code hsp_rls.bind_society(society, proof)} needs a proof only this class can make, because the key
 * is readable by the table owner only (read once at start-up through Flyway's connection). Only {@code com.hsp.common.tenancy}
 * calls it (build rule G-F24-1). Neither the key nor a proof is ever logged.
 */
@Component
public class DatabaseSocietyBinder {

    static final String KEY_SQL = "select key from hsp_rls.binding_key where id = 1";
    static final String BIND_SQL = "select hsp_rls.bind_society(?, ?)";

    private volatile byte[] key;

    /** Reads the key through the OWNER connection (Flyway's). Called once at start by {@link RowLevelSecurityConfig}. */
    public void loadKey(Connection ownerConnection) throws SQLException {
        try (PreparedStatement ps = ownerConnection.prepareStatement(KEY_SQL); ResultSet rs = ps.executeQuery()) {
            if (!rs.next()) {
                throw new IllegalStateException("The server does not start: the society binding key is missing in the database (migration V12 not applied).");
            }
            this.key = rs.getBytes(1);
        }
    }

    public boolean isReady() {
        return key != null;
    }

    /** No-op for no society, NO_SOCIETY and PLATFORM (they see no row). Otherwise binds the society to this transaction. */
    public void bindCurrentSociety(Connection connection) throws SQLException {
        UUID society = SocietyContext.current();
        if (society == null || society.equals(SocietyContext.NO_SOCIETY) || society.equals(SocietyContext.PLATFORM)) {
            return;
        }
        byte[] proof = proof(society);
        try (PreparedStatement ps = connection.prepareStatement(BIND_SQL)) {
            ps.setObject(1, society);
            ps.setBytes(2, proof);
            ps.execute();
        }
    }

    /** proof = mac(key, "society:" + id) */
    byte[] proof(UUID society) {
        byte[] k = key;
        if (k == null) {
            throw new IllegalStateException("The society binding key is not loaded");
        }
        return mac(k, "society:" + society);
    }

    /** SHA-256(key || SHA-256(key || UTF-8(message))): the same bytes as the function mac of the database schema hsp_rls. */
    static byte[] mac(byte[] key, String message) {
        try {
            MessageDigest d = MessageDigest.getInstance("SHA-256");
            d.update(key);
            byte[] inner = d.digest(message.getBytes(StandardCharsets.UTF_8));
            d.update(key);
            return d.digest(inner);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
