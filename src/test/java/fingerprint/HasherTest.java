package fingerprint;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HasherTest {

    private Hasher hasher;

    @BeforeEach
    void setUp() {
        hasher = new Hasher();
    }

    private static List<Peak> randomPeaks(long seed, int count) {
        Random random = new Random(seed);
        List<Peak> peaks = new ArrayList<>();
        int t = 0;
        for (int i = 0; i < count; i++) {
            t += random.nextInt(3);
            peaks.add(new Peak(t, random.nextInt(PeakFinder.MAX_FREQ_BIN)));
        }
        peaks.sort(Comparator.comparingInt(Peak::timeFrame).thenComparingInt(Peak::freqBin));
        return peaks;
    }

    @ParameterizedTest
    @CsvSource({"0,0,0", "1023,1023,1023", "100,150,20", "5,900,64"})
    void packThenUnpackRoundTrips(int f1, int f2, int dt) {
        assertArrayEquals(new int[] {f1, f2, dt}, Hasher.unpack(Hasher.pack(f1, f2, dt)));
    }

    @Test
    void packRejectsValuesThatDoNotFitInTenBits() {
        assertThrows(IllegalArgumentException.class, () -> Hasher.pack(1024, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> Hasher.pack(0, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> Hasher.pack(0, 0, 1024));
    }

    @Test
    void knownPairGivesExpectedHash() {
        List<Fingerprint> result = hasher.hash(List.of(new Peak(10, 100), new Peak(30, 150)));
        assertEquals(1, result.size());
        assertEquals((100 << 20) | (150 << 10) | 20, result.get(0).hash());
        assertEquals(10, result.get(0).timeOffset());
    }

    @Test
    void pairsOutsideTheZoneAreRejected() {
        assertTrue(hasher.hash(List.of(new Peak(10, 100), new Peak(11, 100))).isEmpty());   // too close in time
        assertTrue(hasher.hash(List.of(new Peak(10, 100), new Peak(75, 100))).isEmpty());   // too far in time
        assertTrue(hasher.hash(List.of(new Peak(10, 100), new Peak(30, 300))).isEmpty());   // too far in frequency
    }

    @Test
    void fanOutLimitIsRespected() {
        List<Peak> peaks = new ArrayList<>();
        peaks.add(new Peak(0, 100));
        for (int i = 0; i < 10; i++) {
            peaks.add(new Peak(10 + i, 100));
        }
        long fromFirstAnchor = hasher.hash(peaks).stream().filter(fp -> fp.timeOffset() == 0).count();
        assertEquals(Hasher.FAN_OUT, fromFirstAnchor);
    }

    @Test
    void emptyAndSinglePeakGiveEmptyList() {
        assertTrue(hasher.hash(List.of()).isEmpty());
        assertTrue(hasher.hash(List.of(new Peak(5, 5))).isEmpty());
    }

    @Test
    void sameInputGivesSameHashes() {
        List<Peak> peaks = randomPeaks(7, 60);
        assertEquals(hasher.hash(peaks), hasher.hash(peaks));
    }

    @Test
    void timeShiftChangesOnlyTheOffsets() {
        List<Peak> peaks = randomPeaks(7, 60);
        List<Peak> shifted = new ArrayList<>();
        for (Peak p : peaks) {
            shifted.add(new Peak(p.timeFrame() + 50, p.freqBin()));
        }

        List<Fingerprint> original = hasher.hash(peaks);
        List<Fingerprint> moved = hasher.hash(shifted);

        assertTrue(original.size() > 0);
        assertEquals(original.size(), moved.size());
        for (int i = 0; i < original.size(); i++) {
            assertEquals(original.get(i).hash(), moved.get(i).hash());
            assertEquals(original.get(i).timeOffset() + 50, moved.get(i).timeOffset());
        }
    }

    @Test
    void unsortedInputIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> hasher.hash(List.of(new Peak(20, 1), new Peak(10, 1))));
    }
}
