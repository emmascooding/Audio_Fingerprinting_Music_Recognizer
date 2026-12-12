package ui;

import audio.NoMicrophoneException;
import audio.UnsupportedAudioException;
import db.DatabaseUnavailableException;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;

import java.sql.SQLException;

/** The ONE place where errors become messages for the user. Call it from the JavaFX thread. */
public final class ErrorDialogs {

    private ErrorDialogs() { }

    /** Turns any exception into a short sentence a non-programmer understands. */
    public static String friendly(Throwable t) {
        if (t instanceof UnsupportedAudioException || t instanceof NoMicrophoneException
                || t instanceof EmptyLibraryException) {
            return t.getMessage();
        }
        if (t instanceof DatabaseUnavailableException) {
            return t.getMessage() + ".\nStart the database with:  docker compose up -d db\nthen try again.";
        }
        if (t instanceof SQLException) {
            return "Database error: " + t.getMessage();
        }
        if (t instanceof java.io.IOException) {
            return "The file could not be read: " + t.getMessage();
        }
        if (t instanceof OutOfMemoryError) {
            return "This file is too large to analyse. Try a shorter clip.";
        }
        return "Something unexpected happened (" + t.getClass().getSimpleName() + "): " + t.getMessage();
    }

    public static void show(Throwable t) {
        if (t != null) t.printStackTrace();           // keeps the details for the developers
        Alert alert = new Alert(Alert.AlertType.ERROR, friendly(t));
        alert.setHeaderText(t instanceof EmptyLibraryException ? "Nothing to search yet" : "Something went wrong");
        alert.getDialogPane().getStylesheets().add(Theme.url());
        alert.showAndWait();
    }

    /** Empty library: explain, and offer a button that jumps to the Library tab. */
    public static void emptyLibrary(Runnable goToLibrary) {
        ButtonType open = new ButtonType("Open Library tab", javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
        Alert alert = new Alert(Alert.AlertType.INFORMATION,
                "The library is empty, so there is nothing to compare your clip with.\nAdd some songs first.",
                open, ButtonType.CLOSE);
        alert.setHeaderText("Nothing to search yet");
        alert.getDialogPane().getStylesheets().add(Theme.url());
        alert.showAndWait().ifPresent(b -> { if (b == open) goToLibrary.run(); });
    }
}
