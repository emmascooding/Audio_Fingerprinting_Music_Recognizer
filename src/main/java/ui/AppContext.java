package ui;

import db.Database;
import db.DatabaseUnavailableException;
import db.DbHitLookup;
import db.FingerprintRepository;
import db.LibraryService;
import matching.Matcher;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Everything the tabs share: one DB connection, the services built on it, and ONE worker thread.
 * A JDBC connection must not be used by two threads at once, so every Task that touches the
 * database goes through {@link #run(Runnable)}: they execute one after the other.
 */
public final class AppContext {

    private static AppContext instance;

    public final FingerprintRepository repository;
    public final LibraryService library;
    public final RecognitionService recognition;

    private final Connection connection;
    // Static: it exists before the first connection, so even "connect to the database" runs off the UI thread.
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "db-worker");
        t.setDaemon(true);                 // never keeps the JVM alive after the window closes
        return t;
    });

    private AppContext(Connection connection) {
        this.connection = connection;
        this.repository = new FingerprintRepository(connection);
        this.library = new LibraryService(repository);
        this.recognition = new RecognitionService(repository, new Matcher(new DbHitLookup(repository)));
    }

    /**
     * Connects on first use and reuses the connection afterwards. If the database was down, the
     * next call simply tries again, so the user can start Docker and click the button once more.
     */
    public static synchronized AppContext get() throws DatabaseUnavailableException {
        if (instance != null && !instance.isClosed()) return instance;
        instance = new AppContext(Database.connect());
        return instance;
    }

    /** Queues work on the single DB thread. Start every Task that touches the database with this. */
    public static void run(Runnable task) {
        WORKER.execute(task);
    }

    private void close() {
        try { connection.close(); } catch (SQLException ignored) { }
    }

    private boolean isClosed() {
        try { return connection.isClosed(); } catch (SQLException e) { return true; }
    }

    /** Called when the window closes. */
    public static synchronized void shutdown() {
        WORKER.shutdownNow();
        if (instance != null) instance.close();
        instance = null;
    }
}
