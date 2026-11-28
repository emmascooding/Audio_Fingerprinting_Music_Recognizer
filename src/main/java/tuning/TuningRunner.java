package tuning;

import audio.AudioData;
import audio.WavLoader;
import fingerprint.Fingerprint;
import fingerprint.Fingerprinter;
import matching.MatchResult;
import matching.Matcher;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.*;

/**
 * Usage: TuningRunner [songsFolder] [configLabel]
 * Uses the Fingerprinter exactly as it is. To compare settings, edit the constants by hand,
 * run again with a different label, and the rows are appended to tuning-results.csv.
 */
public final class TuningRunner {

    private static final int CLIPS_PER_SONG = 5;
    private static final int HOP_SAMPLES = 2048;           // 50% overlap of the 4096 frame
    private static final int OFFSET_TOLERANCE_FRAMES = 2;

    private record Row(String config, String experiment, String setting, int songs,
                       int fingerprints, double queryMs, double songAcc, double offsetAcc) {}

    public static void main(String[] args) throws Exception {
        File folder = new File(args.length > 0 ? args[0] : "songs");
        String config = args.length > 1 ? args[1] : "baseline";

        File[] files = folder.listFiles((d, n) -> n.toLowerCase().endsWith(".wav"));
        if (files == null || files.length == 0) {
            System.err.println("No .wav files in " + folder.getAbsolutePath());
            return;
        }
        Arrays.sort(files);

        List<AudioData> songs = new ArrayList<>();
        for (File f : files) {
            AudioData a = WavLoader.loadWav(f);
            if (a.sampleRate() != Fingerprinter.EXPECTED_SAMPLE_RATE) {
                System.err.println("Skipping " + f.getName() + " (" + a.sampleRate()
                        + " Hz, need " + Fingerprinter.EXPECTED_SAMPLE_RATE + " Hz)");
                continue;
            }
            songs.add(a);
        }
        if (songs.isEmpty()) {
            System.err.println("No usable songs. Convert with: ffmpeg -i in.mp3 -t 60 -ar 44100 -ac 1 out.wav");
            return;
        }
        System.out.println("Loaded " + songs.size() + " songs, config: " + config);

        // Fingerprint every song once. The index-size experiments reuse these.
        Fingerprinter fp = new Fingerprinter();
        List<List<Fingerprint>> songFps = new ArrayList<>();
        long t0 = System.nanoTime();
        for (AudioData s : songs) songFps.add(fp.fingerprint(s));
        System.out.printf("Indexed %d songs in %.1f s%n", songs.size(), (System.nanoTime() - t0) / 1e9);

        int all = songs.size();
        List<Row> rows = new ArrayList<>();

        // A: accuracy against index size (clean 10 s clips).
        for (int n : new int[]{5, 10, 20, all}) {
            if (n <= all && (n == all || n < all)) {
                String label = n + " songs";
                if (rows.stream().noneMatch(r -> r.experiment().equals("index size") && r.setting().equals(label))) {
                    rows.add(evaluate(config, "index size", label, fp, songs, songFps, n, 10, Double.NaN));
                }
            }
        }

        // B: accuracy against clip length (all songs, clean).
        for (int sec : new int[]{3, 5, 10}) {
            rows.add(evaluate(config, "clip length", sec + " s", fp, songs, songFps, all, sec, Double.NaN));
        }

        // C: accuracy against noise (all songs, 10 s clips).
        for (double snr : new double[]{20, 10, 5, 0}) {
            rows.add(evaluate(config, "noise", (int) snr + " dB SNR", fp, songs, songFps, all, 10, snr));
        }

        print(rows);
        writeCsv(rows, new File("tuning-results.csv"));
    }

    private static Row evaluate(String config, String experiment, String setting,
                                Fingerprinter fp, List<AudioData> songs,
                                List<List<Fingerprint>> songFps,
                                int songCount, int clipSeconds, double snrDb) {
        // Index = the first songCount songs (fingerprints already computed).
        InMemoryIndex index = new InMemoryIndex();
        for (int id = 0; id < songCount; id++) index.addSong(id, songFps.get(id));
        Matcher matcher = new Matcher(index);

        // Same seeds every time, so every experiment sees the same clips and the same noise.
        Random clipRnd = new Random(42);
        Random noiseRnd = new Random(7);

        int total = 0, correctId = 0, correctOffset = 0;
        long queryNanos = 0;

        for (int id = 0; id < songCount; id++) {
            AudioData song = songs.get(id);
            int clipLen = clipSeconds * song.sampleRate();
            if (song.samples().length <= clipLen) continue;       // song too short for this clip

            for (int c = 0; c < CLIPS_PER_SONG; c++) {
                int start = clipRnd.nextInt(song.samples().length - clipLen);
                float[] samples = Arrays.copyOfRange(song.samples(), start, start + clipLen);
                if (!Double.isNaN(snrDb)) samples = addNoise(samples, snrDb, noiseRnd);
                AudioData clip = new AudioData(samples, song.sampleRate());

                long q0 = System.nanoTime();
                List<MatchResult> res = matcher.match(fp.fingerprint(clip));
                queryNanos += System.nanoTime() - q0;

                total++;
                if (!res.isEmpty() && res.get(0).songId() == id) {
                    correctId++;
                    int expected = start / HOP_SAMPLES;
                    if (Math.abs(res.get(0).offset() - expected) <= OFFSET_TOLERANCE_FRAMES) {
                        correctOffset++;
                    }
                }
            }
        }
        int t = Math.max(total, 1);
        return new Row(config, experiment, setting, songCount, index.totalFingerprints(),
                queryNanos / 1e6 / t, 100.0 * correctId / t, 100.0 * correctOffset / t);
    }

    /** Adds Gaussian noise so that signal power / noise power = snrDb. Result is clamped to [-1, 1]. */
    private static float[] addNoise(float[] x, double snrDb, Random rnd) {
        double power = 0;
        for (float v : x) power += (double) v * v;
        power /= x.length;
        double sigma = Math.sqrt(power / Math.pow(10, snrDb / 10));
        float[] out = new float[x.length];
        for (int i = 0; i < x.length; i++) {
            double v = x[i] + rnd.nextGaussian() * sigma;
            out[i] = (float) Math.max(-1.0, Math.min(1.0, v));
        }
        return out;
    }

    private static void print(List<Row> rows) {
        System.out.printf("%n%-10s %-12s %-12s %5s %12s %9s %8s %8s%n",
                "config", "experiment", "setting", "songs", "fingerprints", "query(ms)", "song %", "offset %");
        for (Row r : rows) {
            System.out.printf("%-10s %-12s %-12s %5d %12d %9.0f %8.1f %8.1f%n",
                    r.config(), r.experiment(), r.setting(), r.songs(), r.fingerprints(),
                    r.queryMs(), r.songAcc(), r.offsetAcc());
        }
    }

    /** Appends to the CSV, so runs with different config labels end up in one file. */
    private static void writeCsv(List<Row> rows, File file) throws Exception {
        boolean isNew = !file.exists();
        try (PrintWriter w = new PrintWriter(new FileWriter(file, true))) {
            if (isNew) {
                w.println("config,experiment,setting,songs,fingerprints,query_ms,song_accuracy,offset_accuracy");
            }
            for (Row r : rows) {
                w.printf(Locale.ROOT, "%s,%s,%s,%d,%d,%.1f,%.1f,%.1f%n",
                        r.config(), r.experiment(), r.setting(), r.songs(), r.fingerprints(),
                        r.queryMs(), r.songAcc(), r.offsetAcc());
            }
        }
        System.out.println("\nSaved " + file.getAbsolutePath());
    }
}