package db;

import javafx.concurrent.Task;

import java.io.File;
import java.io.IOException;


public class LibraryService {

    private final LibraryIndexer indexer;

    public LibraryService(FingerprintRepository repository) {
        this.indexer = new LibraryIndexer(repository);
    }

    public Task<Void> addFolderTask(File folder) {
        return new Task<>() {
            @Override
            protected Void call() throws Exception {
                LibraryIndexer.Report report = indexer.indexFolder(folder, (done, total, message) -> {
                    updateProgress(done, total);
                    updateMessage(message);
                });
                if (report.failed() > 0) {
                    throw new IOException(String.join("\n", report.errors()));
                }
                return null;
            }
        };
    }

    public Task<Void> addSongTask(File file) {
        return new Task<>() {
            @Override
            protected Void call() throws Exception {
                updateMessage("Processing " + file.getName());
                indexer.indexFile(file);
                updateProgress(1, 1);
                return null;
            }
        };
    }
}