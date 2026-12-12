package db;

/** Thrown when the app cannot reach PostgreSQL (Docker not started, wrong port, wrong password...). */
public class DatabaseUnavailableException extends Exception {
    public DatabaseUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
