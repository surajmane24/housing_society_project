package com.hsp.common.tenancy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.stereotype.Component;

/**
 * Start-up check of the database user of the application (ADR-012 D-12, AC-2.6), every profile. It connects as the application
 * role (DB_USERNAME) and refuses a superuser, BYPASSRLS, CREATEROLE, CREATEDB, REPLICATION, the table owner or a member of it,
 * a member of a role with such powers, and an owner of any object. Run BEFORE Flyway, so the migration never grants anything
 * to a wrong role. Messages name the reason and the fix, never a password.
 */
@Component
public class DatabaseRoleCheck {

    static final String PROBLEMS_SQL = """
            SELECT problem FROM (
              SELECT 'is a superuser' AS problem FROM pg_catalog.pg_roles WHERE rolname = current_user AND rolsuper
              UNION ALL SELECT 'has BYPASSRLS' FROM pg_catalog.pg_roles WHERE rolname = current_user AND rolbypassrls
              UNION ALL SELECT 'has CREATEROLE, CREATEDB or REPLICATION' FROM pg_catalog.pg_roles
                        WHERE rolname = current_user AND (rolcreaterole OR rolcreatedb OR rolreplication)
              UNION ALL SELECT 'is the table owner (DB_OWNER_USERNAME) or a member of it'
                        WHERE current_user = ?::text OR pg_catalog.pg_has_role(current_user, (SELECT oid FROM pg_catalog.pg_roles WHERE rolname = ?::text), 'MEMBER')
              UNION ALL SELECT 'owns tables, functions or schemas of this database' WHERE
                   EXISTS (SELECT 1 FROM pg_catalog.pg_class c JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
                           WHERE c.relowner = (SELECT oid FROM pg_catalog.pg_roles WHERE rolname = current_user)
                             AND n.nspname NOT IN ('pg_catalog', 'information_schema') AND n.nspname NOT LIKE 'pg_toast%' AND n.nspname NOT LIKE 'pg_temp%')
                OR EXISTS (SELECT 1 FROM pg_catalog.pg_proc p WHERE p.proowner = (SELECT oid FROM pg_catalog.pg_roles WHERE rolname = current_user)
                             AND p.pronamespace NOT IN (SELECT oid FROM pg_catalog.pg_namespace WHERE nspname IN ('pg_catalog', 'information_schema')))
                OR EXISTS (SELECT 1 FROM pg_catalog.pg_namespace n WHERE n.nspowner = (SELECT oid FROM pg_catalog.pg_roles WHERE rolname = current_user)
                             AND n.nspname NOT LIKE 'pg_%' AND n.nspname <> 'information_schema')
              UNION ALL SELECT 'is a member of a role with special powers' WHERE EXISTS (SELECT 1 FROM pg_catalog.pg_roles r
                        WHERE r.rolname <> current_user AND pg_catalog.pg_has_role(current_user, r.oid, 'MEMBER')
                          AND (r.rolsuper OR r.rolbypassrls OR r.rolcreaterole OR r.rolcreatedb OR r.rolreplication))
              UNION ALL SELECT 'has persistent settings of its own (ALTER ROLE ... SET); as the table owner run "ALTER ROLE ' || current_user || ' RESET ALL" (and "ALTER ROLE ' || current_user || ' IN DATABASE ' || pg_catalog.current_database() || ' RESET ALL")'
                        WHERE EXISTS (SELECT 1 FROM pg_catalog.pg_db_role_setting s
                                      WHERE s.setrole = (SELECT oid FROM pg_catalog.pg_roles WHERE rolname = current_user)
                                        AND s.setdatabase IN (0, (SELECT oid FROM pg_catalog.pg_database WHERE datname = pg_catalog.current_database())))
            ) p
            """;

    /** SEC-1: checked after the migration only, because V13 is what removes the privilege on an existing volume. */
    static final String TEMP_SQL = "SELECT pg_catalog.has_database_privilege(current_user, pg_catalog.current_database(), 'TEMP')";

    /** Connects as the app role; a connection failure becomes the "run pnpm db:app-role" message. */
    public void beforeMigration(DataSource appDataSource, String ownerUser) {
        check(appDataSource, ownerUser == null ? "" : ownerUser, false);
    }

    /** The database user a data source connects as (Flyway's: the table owner). A login failure becomes a message that names the variables. */
    public String currentUserOf(DataSource dataSource) {
        try (Connection c = dataSource.getConnection()) {
            return currentUser(c);
        } catch (SQLException e) {
            throw new IllegalStateException("The server does not start: it cannot log in to the database as the table owner "
                    + "(DB_OWNER_USERNAME, DB_OWNER_PASSWORD); SQLSTATE " + e.getSQLState() + ".");
        }
    }

    /** Same object-ownership check after the migration (the migration must not have made the role an owner). */
    public void afterMigration(DataSource appDataSource) {
        check(appDataSource, "", true);
    }

    private void check(DataSource appDataSource, String ownerUser, boolean checkTemp) {
        List<String> problems = new ArrayList<>();
        String user = "?";
        try (Connection c = appDataSource.getConnection()) {
            user = currentUser(c);
            try (PreparedStatement ps = c.prepareStatement(PROBLEMS_SQL)) {
                ps.setString(1, ownerUser);
                ps.setString(2, ownerUser);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        problems.add(rs.getString(1));
                    }
                }
            }
            if (checkTemp) {
                try (var st = c.createStatement(); ResultSet rs = st.executeQuery(TEMP_SQL)) {
                    if (rs.next() && rs.getBoolean(1)) {
                        problems.add("can create temporary tables (TEMP privilege on the database; run \"REVOKE TEMPORARY ON DATABASE <db> FROM PUBLIC\" and from the role, as the table owner)");
                    }
                }
            }
        } catch (SQLException e) {
            if (isLoginFailure(e)) {
                throw new IllegalStateException("The server does not start: it cannot log in to the database as DB_USERNAME ("
                        + userOf(appDataSource) + "). On an existing local Docker volume run \"pnpm db:app-role\" once (README, \"Database users\").");
            }
            throw new IllegalStateException("The server does not start: the database user of DB_USERNAME cannot be checked (SQLSTATE "
                    + e.getSQLState() + ").");
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("The server does not start: the database user of DB_USERNAME (" + user + ") "
                    + String.join("; ", problems)
                    + ". Set DB_USERNAME and DB_PASSWORD to the application role (hsp_app locally) and DB_OWNER_USERNAME / DB_OWNER_PASSWORD"
                    + " to the table owner. On an existing local Docker volume run \"pnpm db:app-role\" once. See README, \"Database users\".");
        }
    }

    private static String currentUser(Connection c) throws SQLException {
        try (var st = c.createStatement(); ResultSet rs = st.executeQuery("select current_user")) {
            return rs.next() ? rs.getString(1) : "?";
        }
    }

    private static boolean isLoginFailure(SQLException e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SQLException s && ("28P01".equals(s.getSQLState()) || "28000".equals(s.getSQLState()))) {
                return true;
            }
        }
        return false;
    }

    private static String userOf(DataSource ds) {
        if (ds instanceof com.zaxxer.hikari.HikariDataSource h && h.getUsername() != null) {
            return h.getUsername();
        }
        return "the application role";
    }
}
