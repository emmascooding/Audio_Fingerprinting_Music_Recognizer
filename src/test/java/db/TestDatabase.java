package db;

import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.testcontainers.containers.PostgreSQLContainer;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;

final class TestDatabase {
    static final String CHANGELOG = "db/changelog/db.changelog-master.yaml";

    private static PostgreSQLContainer<?> container;

    private TestDatabase() { }

    /** A new connection with reWriteBatchedInserts on (fast batch inserts). */
    static Connection open() throws SQLException {
        return open(true);
    }

    static Connection open(boolean rewriteBatchedInserts) throws SQLException {
        String url;
        String user;
        String password;

        String envUrl = System.getenv("TEST_DB_URL");
        if (envUrl != null && !envUrl.isBlank()) {
            url = envUrl;
            user = env("TEST_DB_USER", "postgres");
            password = env("TEST_DB_PASSWORD", "postgres");
        } else {
            startContainerIfNeeded();
            url = container.getJdbcUrl();
            user = container.getUsername();
            password = container.getPassword();
        }

        Properties props = new Properties();
        props.setProperty("user", user);
        props.setProperty("password", password);
        props.setProperty("reWriteBatchedInserts", Boolean.toString(rewriteBatchedInserts));
        return DriverManager.getConnection(url, props);
    }

    /** Empties the database completely, then applies the Liquibase changelog. */
    static void migrateFresh() throws Exception {
        dropEverything();
        update();
    }

    static void dropEverything() throws SQLException {
        try (Connection c = open(); Statement s = c.createStatement()) {
            s.execute("DROP SCHEMA public CASCADE");
            s.execute("CREATE SCHEMA public");
        }
    }

    static void update() throws Exception {
        try (Connection c = open();
             Liquibase liquibase = newLiquibase(c)) {
            liquibase.update(new Contexts(), new LabelExpression());
        }
    }

    /** Rolls back the last n changesets using the rollback blocks of the changelog. */
    static void rollback(int changesets) throws Exception {
        try (Connection c = open();
             Liquibase liquibase = newLiquibase(c)) {
            liquibase.rollback(changesets, "");
        }
    }

    static boolean tableExists(Connection c, String table) throws SQLException {
        try (var rs = c.getMetaData().getTables(null, "public", table, new String[]{"TABLE"})) {
            return rs.next();
        }
    }

    // Closing a Liquibase object closes the connection it was given, so each call uses its own.
    private static Liquibase newLiquibase(Connection c) throws Exception {
        Database database = DatabaseFactory.getInstance()
                .findCorrectDatabaseImplementation(new JdbcConnection(c));
        return new Liquibase(CHANGELOG, new ClassLoaderResourceAccessor(), database);
    }

    private static synchronized void startContainerIfNeeded() {
        if (container == null) {
            container = new PostgreSQLContainer<>("postgres:16")
                    .withDatabaseName("it_db")
                    .withUsername("test")
                    .withPassword("test");
            container.start();
            Runtime.getRuntime().addShutdownHook(new Thread(container::stop));
        }
    }

    private static String env(String name, String fallback) {
        String v = System.getenv(name);
        return (v == null || v.isBlank()) ? fallback : v;
    }
}
