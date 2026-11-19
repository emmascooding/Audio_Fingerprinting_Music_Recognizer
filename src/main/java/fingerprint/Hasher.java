package fingerprint;

import java.util.ArrayList;
import java.util.List;

/**
 * Combinatorial hashing: every peak (the anchor) is paired with up to FAN_OUT later peaks
 * that lie in its target zone, and each pair becomes one {@link Fingerprint}.
 *
 * <p>Hash layout (30 bits, so the int is never negative):
 * <pre>
 *   bits 29..20  f1 = anchor frequency bin   (10 bits)
 *   bits 19..10  f2 = target frequency bin   (10 bits)
 *   bits  9..0   dt = frames between them    (10 bits)
 * </pre>
 * The anchor time is NOT part of the hash: it is stored as the offset. That is what makes
 * a clip cut from the middle of a song produce the same hashes as the full song.
 */
public class Hasher {

    static final int FAN_OUT = 5;
    static final int MIN_DT = 3;    // frames, avoids pairing a peak with its immediate neighbour
    static final int MAX_DT = 64;   // frames, about 3 s with a 2048-sample hop at 44.1 kHz
    static final int MAX_DF = 90;   // bins, about 1 kHz with 4096-sample frames at 44.1 kHz

    private static final int BITS = 10;
    private static final int MASK = (1 << BITS) - 1;   // 1023

    /**
     * @param peaks peaks sorted by timeFrame (as returned by {@link PeakFinder#find(double[][])})
     * @return one fingerprint per (anchor, target) pair, offset = anchor timeFrame
     * @throws IllegalArgumentException if the list is not sorted by time
     */
    public List<Fingerprint> hash(List<Peak> peaks) {
        requireSortedByTime(peaks);
        List<Fingerprint> result = new ArrayList<>();
        for (int i = 0; i < peaks.size(); i++) {
            Peak anchor = peaks.get(i);
            int paired = 0;
            for (int j = i + 1; j < peaks.size() && paired < FAN_OUT; j++) {
                Peak target = peaks.get(j);
                int dt = target.timeFrame() - anchor.timeFrame();
                if (dt > MAX_DT) {
                    break;   // sorted by time: every later peak is even further away
                }
                if (inZone(anchor, target)) {
                    int hash = pack(anchor.freqBin(), target.freqBin(), dt);
                    result.add(new Fingerprint(hash, anchor.timeFrame()));
                    paired++;
                }
            }
        }
        return result;
    }

    /** Packs three values into one int. Package-private so tests can call it. */
    static int pack(int f1, int f2, int dt) {
        if (f1 < 0 || f1 > MASK || f2 < 0 || f2 > MASK || dt < 0 || dt > MASK) {
            throw new IllegalArgumentException(
                    "value does not fit in 10 bits: f1=" + f1 + " f2=" + f2 + " dt=" + dt);
        }
        return (f1 << (2 * BITS)) | (f2 << BITS) | dt;
    }

    /** Inverse of {@link #pack(int, int, int)}: returns {f1, f2, dt}. */
    static int[] unpack(int hash) {
        return new int[] {
                (hash >>> (2 * BITS)) & MASK,
                (hash >>> BITS) & MASK,
                hash & MASK
        };
    }

    private boolean inZone(Peak anchor, Peak target) {
        int dt = target.timeFrame() - anchor.timeFrame();
        int df = Math.abs(target.freqBin() - anchor.freqBin());
        return dt >= MIN_DT && dt <= MAX_DT && df <= MAX_DF;
    }

    private void requireSortedByTime(List<Peak> peaks) {
        for (int i = 1; i < peaks.size(); i++) {
            if (peaks.get(i).timeFrame() < peaks.get(i - 1).timeFrame()) {
                throw new IllegalArgumentException("peaks must be sorted by timeFrame");
            }
        }
    }
}
