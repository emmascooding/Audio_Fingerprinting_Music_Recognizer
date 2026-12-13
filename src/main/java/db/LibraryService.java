package db;

import audio.AudioData;
import audio.WavLoader;
import db.JamendoService;
import javafx.concurrent.Task;

import java.io.File;
import java.io.IOException;
import java.util.List;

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

    public Task<Void> addMultipleJamendoTracksTask(String query, String apiKey, int limit) {
        return new Task<>() {
            @Override
            protected Void call() throws Exception {
                updateMessage("Searching Jamendo for '" + query + "'...");

                JamendoService jamendo = new JamendoService(apiKey);
                List<JamendoTrack> tracks = jamendo.searchTracks(query, limit);

                if (tracks.isEmpty()) {
                    throw new RuntimeException("No downloadable tracks found for '" + query + "'.");
                }

                int total = tracks.size();
                for (int i = 0; i < total; i++) {
                    JamendoTrack track = tracks.get(i);
                    updateMessage("Processing: " + track.title() + "...");
                    updateProgress(i, total);

                    File mp3File = null;
                    try {
                        mp3File = jamendo.downloadTrack(track.id());

                        // PASS THE REAL NAME AND ARTIST HERE
                        indexer.indexFile(mp3File, track.title(), track.artist());

                    } catch (Exception e) {
                        System.err.println("Failed to download track " + track.id() + ": " + e.getMessage());
                    } finally {
                        if (mp3File != null) mp3File.delete();
                    }
                }
                updateProgress(1, 1);
                return null;
            }
        };
    }
}