package db;

import fingerprint.Fingerprint;
import matching.StoredHit;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Sprint 3 B-01: measures the insert path and the matching query and writes everything the
 * report needs to target/benchmark/. NOT a unit test: run its main() from IntelliJ
 * (green arrow next to main), with Docker running or TEST_DB_URL set.
 *
 * Uses random fingerprints shaped like the real ones (30-bit hash, small offsets) so the
 * numbers measure PostgreSQL, not the signal processing.
 */
public final class DbBenchmark {

    // ---- knobs (lower ROWS_PER_RUN / RUNS if the whole thing takes too long) ----
    private static final int[] BATCH_SIZES = {100, 500, 1_000, 2_000, 5_000, 10_000};
    private static final int ROWS_PER_RUN = 100_000;
    private static final int RUNS = 3;                         // median of RUNS timed runs (+1 warm-up)
    private static final int SONGS = 20;
    private static final int FINGERPRINTS_PER_SONG = 30_000;   // about a 3-minute song
    private static final int CLIP_HASHES = 700;                // about a 10-second clip
    private static final int QUERY_RUNS = 30;

    private static final Path OUT = Path.of("target", "benchmark");
    private static final StringBuilder REPORT = new StringBuilder();

    private DbBenchmark() { }

    public static void main(String[] args) throws Exception {
        Files.createDirectories(OUT);
        TestDatabase.migrateFresh();

        line("# DB benchmark");
        line("");
        line("Rows per insert run: " + ROWS_PER_RUN + ", runs per setting: " + RUNS
                + " (median), PostgreSQL: " + postgresVersion());
        line("");

        int bestBatch = batchSizeExperiment();
        long[] load = loadTwentySongs(bestBatch);
        queryExperiment(load[0]);

        Files.writeString(OUT.resolve("benchmark-report.md"), REPORT.toString());
        System.out.println("\nSaved " + OUT.resolve("benchmark-report.md").toAbsolutePath());
    }

    // ------------------------------------------------------------------ experiment 1

    /** Insert speed for each batch size, with and without reWriteBatchedInserts. Returns the best batch size. */
    private static int batchSizeExperiment() throws Exception {
        line("## 1. Insert speed against batch size");
        line("");
        line("| batch size | rewrite OFF (ms) | rewrite OFF (rows/s) | rewrite ON (ms) | rewrite ON (rows/s) |");
        line("|---:|---:|---:|---:|---:|");

        List<Fingerprint> data = randomFingerprints(new Random(1), ROWS_PER_RUN);
        int best = BATCH_SIZES[0];
        double bestMs = Double.MAX_VALUE;

        for (int batch : BATCH_SIZES) {
            double off = medianInsertMs(false, batch, data);
            double on = medianInsertMs(true, batch, data);
            line(String.format(Locale.ROOT, "| %,d | %.0f | %,.0f | %.0f | %,.0f |",
                    batch, off, ROWS_PER_RUN / off * 1000, on, ROWS_PER_RUN / on * 1000));
            if (on < bestMs) { bestMs = on; best = batch; }
        }
        line("");
        line("Fastest setting: batch size **" + best + "** with reWriteBatchedInserts=true.");
        line("");
        return best;
    }

    private static double medianInsertMs(boolean rewrite, int batchSize, List<Fingerprint> data) throws Exception {
        List<Double> times = new ArrayList<>();
        for (int run = 0; run <= RUNS; run++) {                       // run 0 = warm-up, not counted
            try (Connection c = TestDatabase.open(rewrite)) {
                truncate(c);
                FingerprintRepository repo = new FingerprintRepository(c, batchSize);
                long songId = repo.saveSong("bench", "bench", 180);
                long t0 = System.nanoTime();
                repo.batchInsert(songId, data);
                double ms = (System.nanoTime() - t0) / 1e6;
                if (run > 0) times.add(ms);
            }
        }
        return median(times);
    }

    // ------------------------------------------------------------------ experiment 2

    /** Indexes 20 songs of realistic size with the best batch size. Returns {rows, millis}. */
    private static long[] loadTwentySongs(int batchSize) throws Exception {
        line("## 2. Indexing " + SONGS + " songs (" + FINGERPRINTS_PER_SONG + " fingerprints each)");
        line("");
        long totalMs = 0;
        try (Connection c = TestDatabase.open(true)) {
            truncate(c);
            FingerprintRepository repo = new FingerprintRepository(c, batchSize);
            Random rnd = new Random(2);
            for (int s = 0; s < SONGS; s++) {
                List<Fingerprint> fps = randomFingerprints(rnd, FINGERPRINTS_PER_SONG);
                long t0 = System.nanoTime();
                repo.saveSongWithFingerprints("song-" + s, "bench", 180, fps);
                totalMs += (System.nanoTime() - t0) / 1_000_000;
            }
            try (Statement st = c.createStatement()) {
                st.execute("ANALYZE fingerprints");                    // fresh statistics for the planner
            }
        }
        long rows = (long) SONGS * FINGERPRINTS_PER_SONG;
        line(String.format(Locale.ROOT, "- %,d rows inserted in **%,d ms** (%,.0f rows/s), batch size %d",
                rows, totalMs, rows / (double) totalMs * 1000, batchSize));
        line(String.format(Locale.ROOT, "- average per song: %.0f ms", totalMs / (double) SONGS));
        line("");
        return new long[]{rows, totalMs};
    }

    // ------------------------------------------------------------------ experiment 3

    private static void queryExperiment(long rows) throws Exception {
        line("## 3. Matching query on " + String.format("%,d", rows) + " fingerprints");
        line("");
        try (Connection c = TestDatabase.open(true)) {
            FingerprintRepository repo = new FingerprintRepository(c);
            Set<Integer> clip = clipHashesFromSong(c, 5);

            // --- with the index (the normal situation)
            double withIndexMs = medianQueryMs(repo, clip);
            String planWith = explain(c, clip);
            Files.writeString(OUT.resolve("explain-with-index.txt"), planWith);
            boolean indexUsed = planWith.contains("idx_fingerprints_hash");

            // --- without the index: DDL is transactional in PostgreSQL, so drop it and roll back
            c.setAutoCommit(false);
            double withoutIndexMs;
            String planWithout;
            try (Statement st = c.createStatement()) {
                st.execute("DROP INDEX idx_fingerprints_hash");
                withoutIndexMs = medianQueryMs(repo, clip);
                planWithout = explain(c, clip);
            } finally {
                c.rollback();
                c.setAutoCommit(true);
            }
            Files.writeString(OUT.resolve("explain-without-index.txt"), planWithout);

            line("Clip: " + clip.size() + " distinct hashes (" + QUERY_RUNS + " runs, median).");
            line("");
            line("| | query time (ms) | plan |");
            line("|---|---:|---|");
            line(String.format(Locale.ROOT, "| with idx_fingerprints_hash | %.1f | %s |",
                    withIndexMs, firstNode(planWith)));
            line(String.format(Locale.ROOT, "| index dropped (rolled back afterwards) | %.1f | %s |",
                    withoutIndexMs, firstNode(planWithout)));
            line("");
            line("Index used by the planner: **" + (indexUsed ? "YES" : "NO") + "**. "
                    + String.format(Locale.ROOT, "Speed-up from the index: **%.1fx**.", withoutIndexMs / withIndexMs));
            line("");
            line("Full plans: `target/benchmark/explain-with-index.txt` and `explain-without-index.txt`.");
            line("");
            line("### Plan with the index");
            line("```");
            line(planWith.trim());
            line("```");

            int hits = repo.findHits(clip).size();
            line("");
            line("The query returned " + hits + " hits for this clip.");
        }
    }

    private static double medianQueryMs(FingerprintRepository repo, Set<Integer> clip) throws SQLException {
        repo.findHits(clip);                                           // warm-up
        List<Double> times = new ArrayList<>();
        for (int i = 0; i < QUERY_RUNS; i++) {
            long t0 = System.nanoTime();
            List<StoredHit> hits = repo.findHits(clip);
            times.add((System.nanoTime() - t0) / 1e6);
            if (hits.isEmpty()) throw new IllegalStateException("benchmark clip produced no hits");
        }
        return median(times);
    }

    /** EXPLAIN (ANALYZE, BUFFERS) of the same statement findHits() runs. */
    private static String explain(Connection c, Set<Integer> hashes) throws SQLException {
        String array = hashes.stream().map(String::valueOf).collect(Collectors.joining(",", "'{", "}'::int[]"));
        String sql = "EXPLAIN (ANALYZE, BUFFERS) SELECT song_id, hash, time_offset FROM fingerprints WHERE hash = ANY("
                + array + ")";                                          // ints only, safe to inline
        StringBuilder plan = new StringBuilder();
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) plan.append(rs.getString(1)).append('\n');
        }
        return plan.toString();
    }

    private static String firstNode(String plan) {
        String first = plan.lines().findFirst().orElse("").trim();
        int cut = first.indexOf("  (cost");
        return cut > 0 ? first.substring(0, cut) : first;
    }

    /** A "clip": 400 real hashes taken from one indexed song plus random ones, like a noisy recording. */
    private static Set<Integer> clipHashesFromSong(Connection c, int songIndex) throws SQLException {
        Set<Integer> hashes = new HashSet<>();
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT hash FROM fingerprints f JOIN songs s ON s.id = f.song_id "
                     + "WHERE s.title = 'song-" + songIndex + "' LIMIT 400")) {
            while (rs.next()) hashes.add(rs.getInt(1));
        }
        Random rnd = new Random(3);
        while (hashes.size() < CLIP_HASHES) hashes.add(rnd.nextInt(1 << 30));
        return hashes;
    }

    // ------------------------------------------------------------------ small helpers

    private static List<Fingerprint> randomFingerprints(Random rnd, int n) {
        List<Fingerprint> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) out.add(new Fingerprint(rnd.nextInt(1 << 30), i / 8));
        return out;
    }

    private static void truncate(Connection c) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.execute("TRUNCATE TABLE fingerprints, songs RESTART IDENTITY CASCADE");
        }
    }

    private static String postgresVersion() throws SQLException {
        try (Connection c = TestDatabase.open(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SHOW server_version")) {
            rs.next();
            return rs.getString(1);
        }
    }

    private static double median(List<Double> values) {
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        return sorted.get(sorted.size() / 2);
    }

    private static void line(String s) {
        System.out.println(s);
        REPORT.append(s).append('\n');
    }
}
