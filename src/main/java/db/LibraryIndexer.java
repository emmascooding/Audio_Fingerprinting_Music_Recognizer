package db;
import audio.AudioResampler;
import audio.AudioData;
import audio.UnsupportedAudioException;
import audio.WavLoader;
import fingerprint.Fingerprint;
import fingerprint.Fingerprinter;
import audio.AudioConverter;
import java.io.File;
import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class LibraryIndexer {
    @FunctionalInterface
    public interface ProgressListener {
        void onProgress(int done, int total, String message);
    }

    public enum Outcome {INDEXED, DUPLICATE}

    /**
     * Summary of one indexFolder run.
     */
    public record Report(int indexed, int duplicates, int failed, long elapsedMillis, List<String> errors) {
    }

    private final FingerprintRepository repository;
    private final Fingerprinter fingerprinter;

    public LibraryIndexer(FingerprintRepository repository) {
        this(repository, new Fingerprinter());
    }

    public LibraryIndexer(FingerprintRepository repository, Fingerprinter fingerprinter) {
        this.repository = repository;
        this.fingerprinter = fingerprinter;
    }

    /**
     * Indexes one file unless a song with the same title and duration already exists.
     */
    // Change this method signature:
    public Outcome indexFile(File wav, String customTitle, String customArtist) throws IOException, UnsupportedAudioException, SQLException {
        AudioData audio = WavLoader.loadWav(wav);
        audio = AudioResampler.resampleTo44100(audio);

        // Use the custom title if provided, otherwise use the file name
        String title = (customTitle != null && !customTitle.isBlank()) ? customTitle : wav.getName();
        String artist = (customArtist != null && !customArtist.isBlank()) ? customArtist : "Inconnu";
        int duration = (int) audio.durationSeconds();

        if (repository.songExists(title, duration)) {
            return Outcome.DUPLICATE;
        }
        List<Fingerprint> fingerprints = fingerprinter.fingerprint(audio);
        repository.saveSongWithFingerprints(title, artist, duration, fingerprints);
        return Outcome.INDEXED;
    }

    // Keep the old method for compatibility (so your existing folder adding still works)
    public Outcome indexFile(File wav) throws IOException, UnsupportedAudioException, SQLException {
        return indexFile(wav, null, null);
    }
    /**
     * Indexes every .wav of the folder (sorted by name). A bad file is recorded in the report
     * and does not stop the others. Stops early if the calling thread is interrupted (Task.cancel).
     */
    public Report indexFolder(File folder, ProgressListener listener) {
        long start = System.nanoTime();
        File[] files = folder.listFiles((dir, name) -> {
            String lower = name.toLowerCase();
            return lower.endsWith(".wav") || lower.endsWith(".mp3");
        });
        if (files == null) files = new File[0];
        Arrays.sort(files);

        int indexed = 0, duplicates = 0, failed = 0;
        List<String> errors = new ArrayList<>();

        for (int i = 0; i < files.length; i++) {
            if (Thread.currentThread().isInterrupted()) break;
            File file = files[i];
            if (listener != null) listener.onProgress(i, files.length, "Processing " + file.getName());
            try {
                if (indexFile(file) == Outcome.INDEXED) indexed++;
                else duplicates++;
            } catch (Exception e) {
                failed++;
                errors.add(file.getName() + ": " + e.getMessage());
            }
            if (listener != null) listener.onProgress(i + 1, files.length, "Done " + file.getName());
        }
        long elapsedMillis = (System.nanoTime() - start) / 1_000_000;
        return new Report(indexed, duplicates, failed, elapsedMillis, errors);
    }
}
