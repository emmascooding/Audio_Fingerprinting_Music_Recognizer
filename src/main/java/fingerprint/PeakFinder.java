package fingerprint;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Turns a magnitude spectrogram into a constellation of peaks.
 *
 * <p>A cell is a peak when it is strictly larger than every other cell in a
 * (2*DT+1) x (2*DF+1) neighbourhood and louder than a threshold that is RELATIVE
 * to the loudest cell, so the result does not depend on the volume of the recording.
 * At most {@code MAX_PEAKS_PER_FRAME} peaks are kept per time frame.
 */
public class PeakFinder {

    /** Only bins [0, MAX_FREQ_BIN) are used. Hasher packs a bin into 10 bits, so keep them in sync. */
    static final int MAX_FREQ_BIN = 1024;

    private static final int DT = 8;                          // neighbourhood half-width in frames
    private static final int DF = 15;                         // neighbourhood half-height in bins
    private static final double THRESHOLD_BELOW_MAX_DB = 40.0;
    private static final int MAX_PEAKS_PER_FRAME = 4;
    private static final double EPSILON = 1e-9;               // avoids log10(0)

    /** A local maximum before the per-frame limit is applied. Needs the magnitude, Peak does not have it. */
    private record Candidate(int t, int f, double magnitude) { }

    /**
     * @param spec magnitude spectrogram, indexed {@code spec[timeFrame][freqBin]}
     * @return peaks sorted by timeFrame, then freqBin
     */
    public List<Peak> find(double[][] spec) {
        List<Peak> peaks = new ArrayList<>();
        if (spec.length == 0 || spec[0].length == 0) {
            return peaks;
        }

        double[][] db = toDb(spec);
        int frames = db.length;
        int bins = db[0].length;

        double maxDb = Double.NEGATIVE_INFINITY;
        for (double[] frame : db) {
            for (double value : frame) {
                if (value > maxDb) {
                    maxDb = value;
                }
            }
        }
        double threshold = maxDb - THRESHOLD_BELOW_MAX_DB;

        for (int t = 0; t < frames; t++) {
            List<Candidate> candidates = new ArrayList<>();
            for (int f = 0; f < bins; f++) {
                double value = db[t][f];
                if (value > threshold && isLocalMax(db, t, f)) {
                    candidates.add(new Candidate(t, f, value));
                }
            }
            if (candidates.size() > MAX_PEAKS_PER_FRAME) {
                candidates.sort(Comparator.comparingDouble(Candidate::magnitude).reversed());
                candidates = new ArrayList<>(candidates.subList(0, MAX_PEAKS_PER_FRAME));
            }
            candidates.sort(Comparator.comparingInt(Candidate::f));
            for (Candidate c : candidates) {
                peaks.add(new Peak(c.t(), c.f()));
            }
        }
        return peaks;
    }

    /** Magnitudes to decibels, keeping only the first MAX_FREQ_BIN columns. */
    private double[][] toDb(double[][] spec) {
        int bins = Math.min(spec[0].length, MAX_FREQ_BIN);
        double[][] db = new double[spec.length][bins];
        for (int t = 0; t < spec.length; t++) {
            for (int f = 0; f < bins; f++) {
                db[t][f] = 20.0 * Math.log10(spec[t][f] + EPSILON);
            }
        }
        return db;
    }

    /** True when (t, f) is strictly greater than all other cells of its neighbourhood. */
    private boolean isLocalMax(double[][] db, int t, int f) {
        double value = db[t][f];
        int tStart = Math.max(0, t - DT);
        int tEnd = Math.min(db.length - 1, t + DT);
        int fStart = Math.max(0, f - DF);
        int fEnd = Math.min(db[0].length - 1, f + DF);
        for (int i = tStart; i <= tEnd; i++) {
            for (int j = fStart; j <= fEnd; j++) {
                boolean isSelf = (i == t && j == f);
                if (!isSelf && db[i][j] >= value) {
                    return false;
                }
            }
        }
        return true;
    }
}