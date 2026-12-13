package db;

import audio.AudioData;
import audio.WavLoader;
import db.JamendoService;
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

    // FOR JAMENDO
    public Task<Void> addJamendoTrackTask(String trackId, String apiKey) {
        return new Task<>() {
            @Override
            protected Void call() throws Exception {
                updateMessage("Downloading from Jamendo...");

                JamendoService jamendo = new JamendoService(apiKey);
                File mp3File = jamendo.downloadTrack(trackId);

                updateMessage("Processing " + mp3File.getName());


                indexer.indexFile(mp3File);

                // Cleanup the downloaded file
                mp3File.delete();

                updateProgress(1, 1);
                return null;
            }
        };
    }
}