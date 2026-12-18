package com.hsp.common.tenancy;

import java.sql.SQLException;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a refusal of the database (SQLSTATE 42501: a missing privilege or a row-level security policy, ADR-012 D-10) out of an
 * exception chain. Only reads the exception; it runs no SQL. It lives here, with the other classes that may touch JDBC types, so
 * that the error handler needs none.
 */
public final class DatabaseRefusal {

    private static final Pattern REFUSED_TABLE = Pattern.compile("for table \"?([A-Za-z0-9_.]+)\"?");

    private DatabaseRefusal() {}

    /** The table the database named in a refusal found among the causes ({@code unknown} when it named none), or empty when there is none. */
    public static Optional<String> tableOf(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof SQLException s && "42501".equals(s.getSQLState())) {
                Matcher m = REFUSED_TABLE.matcher(String.valueOf(s.getMessage()));
                return Optional.of(m.find() ? m.group(1) : "unknown");
            }
        }
        return Optional.empty();
    }
}
