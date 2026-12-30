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
 * is readable by the table owner only. Where the application migrates itself (local, tests) it reads the key once through Flyway's connection. On a server
 * the operator chooses it ({@code HSP_DB_BINDING_KEY}, ADR-012 D-11): the migration step stores it, the application gets the same value. Only {@code com.hsp.common.tenancy}
 * calls it (build rule G-F24-1). Neither the key nor a proof is ever logged.
 */
@Component
public class DatabaseSocietyBinder {

    static final String KEY_SQL = "select key from hsp_rls.binding_key where id = 1";
    static final String STORE_SQL = "update hsp_rls.binding_key set key = ? where id = 1 and key <> ?";
    /** {@code HSP_DB_BINDING_KEY}; the start-up guard asks for at least 32 bytes. */
    static final String KEY_SETTING = "hsp.db.binding-key";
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

    /** Stores the key of the operator through the OWNER connection; without a setting the random key of V12 stays. A server that runs with another key can bind no society any more. */
    void storeKey(Connection ownerConnection, String setting) throws SQLException {
        if (setting == null || setting.isBlank()) {
            return;
        }
        byte[] chosen = keyOf(setting);
        try (PreparedStatement ps = ownerConnection.prepareStatement(STORE_SQL)) {
            ps.setBytes(1, chosen);
            ps.setBytes(2, chosen);
            ps.executeUpdate();
        }
    }

    /** Takes the key of the operator and tries it on the application's own connection; nothing is changed. */
    void useKey(Connection connection, String setting) throws SQLException {
        byte[] chosen = keyOf(setting == null ? "" : setting);
        UUID nobody = UUID.randomUUID();
        try (PreparedStatement ps = connection.prepareStatement(BIND_SQL)) {
            ps.setObject(1, nobody);
            ps.setBytes(2, mac(chosen, "society:" + nobody));
            ps.execute(); // auto-commit: the binding ends with the statement
        } catch (SQLException e) {
            if ("42501".equals(e.getSQLState())) {
                throw new StartRefusedException("HSP_DB_BINDING_KEY is not the key that the migration step stored. Give both the same value." + DatabaseStart.RUN_THE_STEP);
            }
            throw e;
        }
        this.key = chosen;
    }

    private static byte[] keyOf(String setting) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(setting.strip().getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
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
