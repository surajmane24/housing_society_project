package com.hsp.common.tenancy;

import com.hsp.common.config.StartupSettingsGuard;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.CoreErrorCode;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.flywaydb.core.api.output.ValidateOutput;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * The two ways to the right version of the database (ADR-019, B-030). {@link #migrate}: the table owner runs the migrations; that is the command {@code migrate}, and
 * the start of the application on a developer machine and in tests. {@link #compare}: what an application on a server does instead. It has no owner password, changes
 * nothing and refuses to start when the database is not exactly at its version.
 */
@Component
public class DatabaseStart {

    /** Versions before and after a migration; {@code before} is null for an empty database. */
    public record Versions(String before, String after) {}

    static final String RUN_THE_STEP = " Run the migration step first.";
    private static final Logger log = LoggerFactory.getLogger(DatabaseStart.class);

    private final DatabaseRoleCheck roles;
    private final DatabaseSocietyBinder binder;
    private final Environment environment;

    public DatabaseStart(DatabaseRoleCheck roles, DatabaseSocietyBinder binder, Environment environment) {
        this.roles = roles;
        this.binder = binder;
        this.environment = environment;
    }

    /**
     * Role check BEFORE Flyway (so no grant goes to a wrong role), migrate, the binding key, check again. V13 takes the right to make temporary tables away, so a database
     * that is older is asked for it only afterwards; one that has V13, for example a backup in a new database, before anything is changed (B-106).
     *
     * @throws MigrationRefusedException when one of the checks says no
     */
    public Versions migrate(Flyway flyway, DataSource application) {
        DataSource ownerSource = flyway.getConfiguration().getDataSource();
        // the owner is whoever Flyway really connects as (its configuration does not always carry the user name)
        String ownerName = roles.currentUserOf(ownerSource);
        if (StartupSettingsGuard.MIGRATE.equals(environment.getProperty("hsp.command"))) {
            refuseSuperuser(ownerSource, ownerName);
        }
        MigrationInfo current = flyway.info().current();
        String before = versionOf(current);
        try {
            roles.beforeMigration(application, ownerName);
            if (current != null && current.getVersion() != null && current.getVersion().isAtLeast("13")) {
                roles.afterMigration(application);
            }
        } catch (IllegalStateException e) {
            throw new MigrationRefusedException(null, e);
        }
        flyway.migrate();
        String after = versionOf(flyway.info().current());
        try {
            useDatabase(ownerSource, application);
        } catch (IllegalStateException e) {
            throw new MigrationRefusedException(after, e);
        }
        return new Versions(before, after);
    }

    private void useDatabase(DataSource ownerSource, DataSource application) {
        try (Connection owner = ownerSource.getConnection()) {
            binder.storeKey(owner, environment.getProperty(DatabaseSocietyBinder.KEY_SETTING));
            binder.loadKey(owner);
        } catch (SQLException e) {
            throw new StartRefusedException("The server does not start: the society binding key cannot be read through the owner connection.", e);
        }
        roles.afterMigration(application);
    }

    /** Reads the history through the application's own connection and writes nothing. */
    public void compare(Flyway flyway, DataSource application) {
        String ownerName = ownerOfTheTables(application);
        refuseSuperuser(application, ownerName);
        roles.beforeMigration(application, ownerName);
        // the migrations of this version against a history that does not exist: read only, and no right to the real one is needed
        String needed = newest(Flyway.configure().configuration(flyway.getConfiguration()).dataSource(application).table("hsp_no_history").load());
        switch (history(application)) {
            case NONE -> throw new StartRefusedException("The database is empty, this version needs " + needed + "." + RUN_THE_STEP);
            // V36 gives the application the right to read it
            case HIDDEN -> throw new StartRefusedException("The database is older than V36, this version needs " + needed + "." + RUN_THE_STEP);
            case READABLE -> { }
        }
        // no pattern to ignore: also a migration that only a newer version knows is a difference
        Flyway own = Flyway.configure().configuration(flyway.getConfiguration()).dataSource(application).ignoreMigrationPatterns(new String[0]).load();
        String at = versionOf(own.info().current());
        for (MigrationInfo m : own.info().all()) {
            if (m.getState() == MigrationState.PENDING) {
                throw new StartRefusedException("The database is at " + at + ", this version needs " + needed + "." + RUN_THE_STEP);
            }
        }
        for (ValidateOutput problem : own.validateWithResult().invalidMigrations) {
            String version = "V" + problem.version;
            if (problem.errorDetails != null && problem.errorDetails.errorCode == CoreErrorCode.APPLIED_VERSIONED_MIGRATION_NOT_RESOLVED) {
                throw new StartRefusedException("The database is at " + at + " and this version does not know " + version + ". Start the version that belongs to the database.");
            }
            throw new StartRefusedException("The database is at " + at + ", but its migration " + version + " is not the one of this version. Nothing was changed; find out which version made it.");
        }
        try (Connection c = application.getConnection()) {
            binder.useKey(c, environment.getProperty(DatabaseSocietyBinder.KEY_SETTING));
        } catch (SQLException e) {
            throw new StartRefusedException("The server does not start: the society binding key cannot be checked (SQLSTATE " + e.getSQLState() + ").", e);
        }
        roles.afterMigration(application);
        log.info("The database is at {}, as this version needs. This server runs no migration.", at);
    }

    /** AC-B030.1: on a server the owner of the tables has no superuser rights. A developer's database has one user for both. */
    private void refuseSuperuser(DataSource source, String ownerName) {
        if (ownerName == null || !StartupSettingsGuard.isStrict(environment)) {
            return;
        }
        try (Connection c = source.getConnection(); var ps = c.prepareStatement("select rolsuper from pg_catalog.pg_roles where rolname = ?")) {
            ps.setString(1, ownerName);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next() && rs.getBoolean(1)) {
                    throw new StartRefusedException("The owner of the tables (DB_OWNER_USERNAME) is a superuser of the database. Use a role without superuser rights, see README, \"Server\".");
                }
            }
        } catch (SQLException e) {
            throw new StartRefusedException("The rights of the owner of the tables cannot be checked (SQLSTATE " + e.getSQLState() + ").", e);
        }
    }

    private enum History { NONE, HIDDEN, READABLE }

    private static History history(DataSource source) {
        return ask(source, """
                select case when to_regclass('flyway_schema_history') is null then 'NONE'
                            when has_table_privilege('flyway_schema_history', 'SELECT') then 'READABLE' else 'HIDDEN' end
                """, History::valueOf);
    }

    private static String ownerOfTheTables(DataSource source) {
        return ask(source, "select (select pg_catalog.pg_get_userbyid(relowner) from pg_catalog.pg_class where oid = to_regclass('flyway_schema_history'))::text", s -> s);
    }

    private static <T> T ask(DataSource source, String sql, java.util.function.Function<String, T> read) {
        try (Connection c = source.getConnection(); Statement s = c.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return read.apply(rs.getString(1));
        } catch (SQLException e) {
            throw new StartRefusedException("The server does not start: it cannot look into the database as DB_USERNAME (SQLSTATE " + e.getSQLState() + ").", e);
        }
    }

    private static String newest(Flyway flyway) {
        MigrationInfo[] all = flyway.info().pending();
        return all.length == 0 ? "no migration" : versionOf(all[all.length - 1]);
    }

    private static String versionOf(MigrationInfo info) {
        return info == null || info.getVersion() == null ? null : "V" + info.getVersion();
    }
}
