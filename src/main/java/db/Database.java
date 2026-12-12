package db;

import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Opens the JDBC connection. Settings come from environment variables, with defaults that match
 * liquibase.properties, so "docker compose up" + "run the app" works with no configuration.
 */
public final class Database {

    private static final String CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static boolean migrated;

    private Database() { }

    /**
     * Connection for the app. The first call also applies the Liquibase changelog, so a fresh
     * empty PostgreSQL (docker compose up -d) becomes ready by itself: no manual SQL, no CLI.
     */
    public static synchronized Connection connect() throws DatabaseUnavailableException {
        if (!migrated) {
            migrate();
            migrated = true;
        }
        return open();
    }

    /** Liquibase update (idempotent: already-applied changesets are skipped). */
    private static void migrate() throws DatabaseUnavailableException {
        // Closing a Liquibase object closes the connection it was given, so it gets its own.
        try (Connection c = open();
             Liquibase liquibase = new Liquibase(CHANGELOG, new ClassLoaderResourceAccessor(),
                     DatabaseFactory.getInstance().findCorrectDatabaseImplementation(new JdbcConnection(c)))) {
            liquibase.update(new Contexts(), new LabelExpression());
        } catch (DatabaseUnavailableException e) {
            throw e;
        } catch (Exception e) {
            throw new DatabaseUnavailableException("The database schema could not be created/updated.", e);
        }
    }

    private static Connection open() throws DatabaseUnavailableException {
        String host = env("DB_HOST", "localhost");
        String port = env("DB_PORT", "5432");
        String name = env("DB_NAME", "audio_db");
        String url = "jdbc:postgresql://" + host + ":" + port + "/" + name;

        Properties props = new Properties();
        props.setProperty("user", env("DB_USER", "postgres"));
        props.setProperty("password", env("DB_PASSWORD", "postgres"));
        props.setProperty("reWriteBatchedInserts", "true");   // fast batch inserts
        props.setProperty("connectTimeout", "5");             // seconds: fail fast if the DB is down

        try {
            return DriverManager.getConnection(url, props);
        } catch (SQLException e) {
            throw new DatabaseUnavailableException(
                    "Cannot reach the database at " + host + ":" + port + "/" + name, e);
        }
    }

    private static String env(String key, String fallback) {
        String v = System.getenv(key);
        return v == null || v.isBlank() ? fallback : v;
    }
}
