package db;

import javafx.concurrent.Task;
import java.io.File;


public class LibraryService {

    private final LibraryIndexer indexer;

    public LibraryService(FingerprintRepository repository) { this(new LibraryIndexer(repository));}

    public LibraryService(LibraryIndexer indexer) {
        this.indexer = indexer;
    }

    public Task<Void> addFolderTask(File folder) {
        return new Task<>() {
            @Override
            protected Void call() {
                LibraryIndexer.Report report = indexer.indexFolder(folder, (done, total, message) -> {
                    updateMessage(message);
                    updateProgress(done, total);
                });
                updateMessage(String.format("Finished: %d indexed, %d already in library, %d failed",
                        report.indexed(), report.duplicates(), report.failed()));
                return null;
            }
        };
    }

    public Task<Void> addSongTask(File wav) {
        return new Task<>() {
            @Override
            protected Void call() throws Exception {
                updateMessage("Processing " + wav.getName());
                LibraryIndexer.Outcome outcome = indexer.indexFile(wav);
                updateProgress(1, 1);
                updateMessage(outcome == LibraryIndexer.Outcome.INDEXED
                        ? "Indexed " + wav.getName()
                        : wav.getName() + " is already in the library");
                return null;
            }
        };
    }
}