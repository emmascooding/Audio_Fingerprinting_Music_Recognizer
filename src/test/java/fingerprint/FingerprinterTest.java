package fingerprint;

import audio.AudioData;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FingerprinterTest {

    private static final int SAMPLE_RATE = Fingerprinter.EXPECTED_SAMPLE_RATE;
    private static final int HOP = 2048;   // ADAPT: must equal the hop size of your Spectrogram

    private final Fingerprinter fingerprinter = new Fingerprinter();

    private static AudioData song(long seed, double seconds) {
        return SignalGenerator.toAudio(SignalGenerator.pluckSequence(seed, seconds, 0.5, SAMPLE_RATE), SAMPLE_RATE);
    }

    @Test
    void syntheticSignalGivesNonEmptyDeterministicResult() {
        AudioData audio = song(42, 10);
        List<Fingerprint> first = fingerprinter.fingerprint(audio);
        List<Fingerprint> second = fingerprinter.fingerprint(audio);
        assertFalse(first.isEmpty());
        assertEquals(first, second);
    }

    @Test
    void unsupportedSampleRateThrows() {
        AudioData audio = SignalGenerator.toAudio(SignalGenerator.sine(440, 1, 8000), 8000);
        assertThrows(IllegalArgumentException.class, () -> fingerprinter.fingerprint(audio));
    }

    @Test
    void peaksAreSortedByTime() {
        List<Peak> peaks = fingerprinter.peaks(song(42, 10));
        assertFalse(peaks.isEmpty());
        for (int i = 1; i < peaks.size(); i++) {
            assertTrue(peaks.get(i).timeFrame() >= peaks.get(i - 1).timeFrame());
        }
    }

    @Test
    void subClipSharesHashesWithTheFullSignalAtOneConstantOffset() {
        int startFrame = 172;                                  // start the clip exactly on a frame boundary
        float[] fullSamples = SignalGenerator.pluckSequence(42, 20, 0.5, SAMPLE_RATE);
        int from = startFrame * HOP;
        float[] clipSamples = Arrays.copyOfRange(fullSamples, from, from + 5 * SAMPLE_RATE);

        List<Fingerprint> full = fingerprinter.fingerprint(SignalGenerator.toAudio(fullSamples, SAMPLE_RATE));
        List<Fingerprint> clip = fingerprinter.fingerprint(SignalGenerator.toAudio(clipSamples, SAMPLE_RATE));
        assertFalse(clip.isEmpty());

        Map<Integer, List<Integer>> fullOffsetsByHash = new HashMap<>();
        for (Fingerprint fp : full) {
            fullOffsetsByHash.computeIfAbsent(fp.hash(), h -> new ArrayList<>()).add(fp.timeOffset());
        }

        int shared = 0;
        Map<Integer, Integer> histogram = new HashMap<>();
        for (Fingerprint fp : clip) {
            List<Integer> offsets = fullOffsetsByHash.get(fp.hash());
            if (offsets != null) {
                shared++;
                for (int offset : offsets) {
                    histogram.merge(offset - fp.timeOffset(), 1, Integer::sum);
                }
            }
        }

        int bestDifference = Integer.MIN_VALUE;
        int bestCount = -1;
        for (Map.Entry<Integer, Integer> entry : histogram.entrySet()) {
            if (entry.getValue() > bestCount) {
                bestCount = entry.getValue();
                bestDifference = entry.getKey();
            }
        }

        assertTrue(shared >= clip.size() * 0.5, "only " + shared + " of " + clip.size() + " clip hashes found");
        assertEquals(startFrame, bestDifference);
    }
}