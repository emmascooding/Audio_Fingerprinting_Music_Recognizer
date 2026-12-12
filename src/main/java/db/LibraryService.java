package db;

import audio.AudioData;
import audio.WavLoader;
import javafx.concurrent.Task;

import java.io.File;
import java.util.List;

import fingerprint.Fingerprint;
import fingerprint.Fingerprinter;

public class LibraryService {

    private final FingerprintRepository repository;

    public LibraryService(FingerprintRepository repository) {
        this.repository = repository;
    }

    public Task<Void> addFolderTask(File folder) {
        return new Task<>() {
            @Override
            protected Void call() throws Exception {
                File[] files = folder.listFiles((dir, name) -> name.toLowerCase().endsWith(".wav"));
                if (files == null || files.length == 0) return null;

                for (int i = 0; i < files.length; i++) {
                    updateMessage("Traitement de " + files[i].getName());

                    AudioData audio = WavLoader.loadWav(files[i]);

                    Fingerprinter fingerprinter = new Fingerprinter();
                    List<Fingerprint> fps = fingerprinter.fingerprint(audio);

                    long songId = repository.saveSong(files[i].getName(), "Inconnu", (int) audio.durationSeconds());
                    repository.batchInsert(songId, fps);

                    updateProgress(i + 1, files.length);
                }
                return null;
            }
        };
    }
    public Task<Void> addSongTask(File file) {
        return new Task<>() {
            @Override
            protected Void call() throws Exception {
                updateMessage("Traitement de " + file.getName());

                AudioData audio = WavLoader.loadWav(file);

                Fingerprinter fingerprinter = new Fingerprinter();
                List<Fingerprint> fps = fingerprinter.fingerprint(audio);

                long songId = repository.saveSong(file.getName(), "Inconnu", (int) audio.durationSeconds());
                repository.batchInsert(songId, fps);

                updateProgress(1, 1);
                return null;
            }
        };
    }
}