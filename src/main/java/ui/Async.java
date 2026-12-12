package ui;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.concurrent.Task;

import java.util.function.Consumer;

/** Small helpers so every tab starts background work the same way. */
final class Async {

    /** True while the Library tab is indexing: the other tabs disable their buttons (one DB thread). */
    static final BooleanProperty INDEXING = new SimpleBooleanProperty(false);

    private Async() { }

    /**
     * Connects to the database OFF the UI thread, then calls {@code ready} back ON the UI thread.
     * Needed when a service must be asked to build a Task (LibraryService.addSongTask...).
     */
    static void withContext(Consumer<AppContext> ready) {
        Task<AppContext> connect = new Task<>() {
            @Override protected AppContext call() throws Exception {
                return AppContext.get();
            }
        };
        connect.setOnSucceeded(e -> ready.accept(connect.getValue()));
        connect.setOnFailed(e -> ErrorDialogs.show(connect.getException()));
        AppContext.run(connect);
    }
}
