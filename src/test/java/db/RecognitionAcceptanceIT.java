package db;

import audio.AudioData;
import audio.WavLoader;
import dsp.RobustnessEngine;
import dsp.Spectrogram;
import fingerprint.Fingerprinter;
import matching.MatchResult;
import matching.Matcher;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Acceptance scenario (Sprint 3, B-02) and Jenkins "Recognition check" stage:
 * index a folder of 20 songs into PostgreSQL, then recognise 10-second clips that went through
 * a WAV file. Runs with failsafe (name ends in IT):
 * {@code mvn test-compile failsafe:integration-test failsafe:verify -Dit.test=RecognitionAcceptanceIT}
 */
class RecognitionAcceptanceIT {

    private static final int SONG_COUNT = 20;
    private static final double SYNTHETIC_SONG_SECONDS = 30;
    private static final int CLIP_SECONDS = 10;
    private static final double NOISY_SNR_DB = 10;

    private static final int MIN_CONFIDENT_SCORE = 15;     // calibrated: true matches score 30+, strangers 3 or less
    private static final int OFFSET_TOLERANCE_FRAMES = 2;
    private static final double MIN_CLEAN_ACCURACY = 0.95;
    private static final double MIN_NOISY_ACCURACY = 0.80;

    @TempDir
    static Path tmp;

    private static Connection connection;
    private static FingerprintRepository repository;
    private static Matcher matcher;
    private static File songsFolder;
    private static boolean syntheticTracks;
    private static long indexMillis;

    @BeforeAll
    static void indexTheLibrary() throws Exception {
        TestDatabase.migrateFresh();
        connection = TestDatabase.open();
        repository = new FingerprintRepository(connection);
        matcher = new Matcher(new DbHitLookup(repository));

        File real = TestTracks.realTracksFolder();
        syntheticTracks = (real == null);
        if (syntheticTracks) {
            Path dir = tmp.resolve("songs");
            dir.toFile().mkdirs();
            TestTracks.writeSyntheticTracks(dir, SONG_COUNT, SYNTHETIC_SONG_SECONDS);
            songsFolder = dir.toFile();
        } else {
            songsFolder = real;
        }

        LibraryIndexer.Report report = new LibraryIndexer(repository).indexFolder(songsFolder, null);
        indexMillis = report.elapsedMillis();
        System.out.printf("[acceptance] %s tracks, indexed %d, duplicates %d, failed %d in %d ms%n",
                syntheticTracks ? "synthetic" : "real", report.indexed(), report.duplicates(),
                report.failed(), report.elapsedMillis());
        assertTrue(report.failed() == 0,
                "some tracks could not be indexed (real tracks must be 44.1 kHz WAV): " + report.errors());
    }

    @AfterAll
    static void close() throws Exception {
        if (connection != null) connection.close();
    }

    @Test
    void allSongsAreStored() throws Exception {
        int expected = syntheticTracks ? SONG_COUNT : TestTracks.wavs(songsFolder).length;
        assertEquals(expected, count("SELECT COUNT(*) FROM songs"), "songs in the database");
        assertTrue(count("SELECT COUNT(*) FROM fingerprints") > 0, "fingerprints were stored");
        System.out.printf("[acceptance] indexing time for %d songs: %d ms%n", expected, indexMillis);
    }

    @Test
    void indexingTheSameFolderTwiceCreatesNoDuplicates() throws Exception {
        int songsBefore = count("SELECT COUNT(*) FROM songs");
        long fingerprintsBefore = countLong("SELECT COUNT(*) FROM fingerprints");

        LibraryIndexer.Report second = new LibraryIndexer(repository).indexFolder(songsFolder, null);

        assertEquals(0, second.indexed(), "nothing new should be indexed");
        assertEquals(songsBefore, second.duplicates(), "every song should be detected as a duplicate");
        assertEquals(songsBefore, count("SELECT COUNT(*) FROM songs"));
        assertEquals(fingerprintsBefore, countLong("SELECT COUNT(*) FROM fingerprints"));
    }

    @Test
    void cleanClipsFromAFileAreRecognisedAtTheRightOffset() throws Exception {
        Result r = recogniseClipOfEverySong(Double.NaN, 42);
        System.out.printf("[acceptance] clean %d s clips: song %d/%d, offset %d/%d%n",
                CLIP_SECONDS, r.correctSong, r.total, r.correctOffset, r.total);
        assertTrue(r.songAccuracy() >= MIN_CLEAN_ACCURACY, "clean song accuracy was " + r.songAccuracy());
        assertTrue(r.offsetAccuracy() >= MIN_CLEAN_ACCURACY, "clean offset accuracy was " + r.offsetAccuracy());
    }

    @Test
    void noisyClipsAreStillRecognised() throws Exception {
        Result r = recogniseClipOfEverySong(NOISY_SNR_DB, 43);
        System.out.printf("[acceptance] %.0f dB SNR %d s clips: song %d/%d%n",
                NOISY_SNR_DB, CLIP_SECONDS, r.correctSong, r.total);
        assertTrue(r.songAccuracy() >= MIN_NOISY_ACCURACY, "noisy song accuracy was " + r.songAccuracy());
    }

    @Test
    void aSongThatIsNotInTheLibraryIsNotConfidentlyMatched() throws Exception {
        assumeTrue(syntheticTracks, "only meaningful with the synthetic tracks");
        AudioData stranger = new AudioData(TestTracks.syntheticSamples(99_999, 12), TestTracks.SAMPLE_RATE);
        File clipFile = tmp.resolve("stranger.wav").toFile();
        TestTracks.writeWav(clipFile, RobustnessEngine.cut(stranger, 0, CLIP_SECONDS));

        List<MatchResult> results = matcher.match(new Fingerprinter().fingerprint(WavLoader.loadWav(clipFile)));

        int top = results.isEmpty() ? 0 : results.get(0).score();
        assertTrue(top < MIN_CONFIDENT_SCORE, "a stranger scored " + top + ", should be below " + MIN_CONFIDENT_SCORE);
    }

    // ------------------------------------------------------------------ helpers

    private record Result(int total, int correctSong, int correctOffset) {
        double songAccuracy() { return total == 0 ? 0 : (double) correctSong / total; }
        double offsetAccuracy() { return total == 0 ? 0 : (double) correctOffset / total; }
    }

    /** For each indexed song: cut a clip, (optionally add noise), save it as WAV, load it, recognise it. */
    private Result recogniseClipOfEverySong(double snrDb, long seed) throws Exception {
        Map<String, Long> idByTitle = songIds();
        Fingerprinter fingerprinter = new Fingerprinter();
        Random startRandom = new Random(seed);
        Random noiseRandom = new Random(seed + 1000);

        int total = 0, correctSong = 0, correctOffset = 0;
        File[] songs = TestTracks.wavs(songsFolder);
        java.util.Arrays.sort(songs);

        for (File songFile : songs) {
            AudioData song = WavLoader.loadWav(songFile);
            int maxStart = (int) song.durationSeconds() - CLIP_SECONDS - 1;
            if (maxStart < 1) continue;                                  // song too short for a clip
            int startSeconds = startRandom.nextInt(maxStart);

            AudioData clip = RobustnessEngine.cut(song, startSeconds, CLIP_SECONDS);
            if (!Double.isNaN(snrDb)) clip = RobustnessEngine.addNoise(clip, snrDb, noiseRandom);

            File clipFile = tmp.resolve("clip-" + total + ".wav").toFile();
            TestTracks.writeWav(clipFile, clip);                         // the clip really goes through a file
            List<MatchResult> results = matcher.match(fingerprinter.fingerprint(WavLoader.loadWav(clipFile)));

            total++;
            if (results.isEmpty()) continue;
            MatchResult best = results.get(0);
            if (best.songId() == idByTitle.get(songFile.getName()) && best.score() >= MIN_CONFIDENT_SCORE) {
                correctSong++;
                long expectedFrame = Math.round(startSeconds * (double) song.sampleRate() / Spectrogram.DEFAULT_HOP);
                if (Math.abs(best.offset() - expectedFrame) <= OFFSET_TOLERANCE_FRAMES) correctOffset++;
            }
        }
        return new Result(total, correctSong, correctOffset);
    }

    private Map<String, Long> songIds() throws Exception {
        Map<String, Long> ids = new HashMap<>();
        try (Statement s = connection.createStatement();
             ResultSet rs = s.executeQuery("SELECT id, title FROM songs")) {
            while (rs.next()) ids.put(rs.getString("title"), rs.getLong("id"));
        }
        return ids;
    }

    private int count(String sql) throws Exception {
        return (int) countLong(sql);
    }

    private long countLong(String sql) throws Exception {
        try (Statement s = connection.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }
}
