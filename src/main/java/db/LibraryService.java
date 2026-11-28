package db;
import fingerprint.Fingerprinter;
import fingerprint.Fingerprint;
import audio.AudioData;
import audio.WavLoader;
import javafx.concurrent.Task;
import java.io.File;
import java.util.List;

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

                    // 1. Charger le WAV
                    AudioData audio = WavLoader.loadWav(files[i]);

                    // 2. Générer les empreintes (Membre A)
                    List<Fingerprint> fps =new Fingerprinter().fingerprint(audio);

                    // 3. Sauvegarder en base
                    long songId = repository.saveSong(files[i].getName(), "Inconnu", (int) audio.durationSeconds());
                    repository.batchInsert(songId, fps);

                    // 4. Progression
                    updateProgress(i + 1, files.length);
                }
                return null;
            }
        };
    }
}