package fingerprint;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PeakFinderTest {

    private static final int FRAMES = 60;
    private static final int BINS = PeakFinder.MAX_FREQ_BIN;

    private PeakFinder finder;

    @BeforeEach
    void setUp() {
        finder = new PeakFinder();
    }

    private static double[][] emptySpec() {
        return new double[FRAMES][BINS];
    }

    @Test
    void singleSpikeIsFound() {
        double[][] spec = emptySpec();
        spec[20][100] = 10;
        assertEquals(List.of(new Peak(20, 100)), finder.find(spec));
    }

    @Test
    void weakerNeighbourIsSuppressed() {
        double[][] spec = emptySpec();
        spec[20][100] = 10;
        spec[22][105] = 8;     // inside the neighbourhood of the louder one
        assertEquals(List.of(new Peak(20, 100)), finder.find(spec));
    }

    @Test
    void distantSpikesBothSurvive() {
        double[][] spec = emptySpec();
        spec[10][100] = 10;
        spec[40][400] = 9;
        assertEquals(List.of(new Peak(10, 100), new Peak(40, 400)), finder.find(spec));
    }

    @Test
    void belowThresholdIsIgnored() {
        double[][] spec = emptySpec();
        spec[10][100] = 10;
        spec[40][400] = 0.01;  // 60 dB below the loud spike, threshold is 40 dB
        assertEquals(List.of(new Peak(10, 100)), finder.find(spec));
    }

    @Test
    void peaksAtAllFourEdgesDoNotThrow() {
        double[][] spec = emptySpec();
        spec[0][0] = 10;
        spec[0][BINS - 1] = 10;
        spec[FRAMES - 1][0] = 10;
        spec[FRAMES - 1][BINS - 1] = 10;
        List<Peak> expected = List.of(
                new Peak(0, 0), new Peak(0, BINS - 1),
                new Peak(FRAMES - 1, 0), new Peak(FRAMES - 1, BINS - 1));
        assertEquals(expected, finder.find(spec));
    }

    @Test
    void sameSignalAtQuarterGainGivesSamePeaks() {
        Random random = new Random(1);
        double[][] loud = emptySpec();
        for (double[] frame : loud) {
            for (int f = 0; f < BINS; f++) {
                frame[f] = random.nextDouble() * 0.001;    // background noise
            }
        }
        loud[10][50] = 10;
        loud[30][200] = 7;
        loud[50][600] = 12;

        double[][] quiet = new double[FRAMES][BINS];
        for (int t = 0; t < FRAMES; t++) {
            for (int f = 0; f < BINS; f++) {
                quiet[t][f] = loud[t][f] * 0.25;
            }
        }

        List<Peak> loudPeaks = finder.find(loud);
        assertEquals(3, loudPeaks.size());
        assertEquals(loudPeaks, finder.find(quiet));
    }

    @Test
    void outputIsSortedByTimeThenFrequency() {
        double[][] spec = emptySpec();
        spec[30][500] = 10;
        spec[30][100] = 10;
        spec[10][300] = 10;
        spec[50][50] = 10;
        List<Peak> expected = List.of(
                new Peak(10, 300), new Peak(30, 100), new Peak(30, 500), new Peak(50, 50));
        assertEquals(expected, finder.find(spec));
    }

    @Test
    void onlyTheStrongestPeaksPerFrameAreKept() {
        double[][] spec = emptySpec();
        for (int i = 0; i < 6; i++) {
            spec[20][50 + 100 * i] = i + 1;    // magnitudes 1..6, far apart in frequency
        }
        List<Peak> expected = List.of(
                new Peak(20, 250), new Peak(20, 350), new Peak(20, 450), new Peak(20, 550));
        assertEquals(expected, finder.find(spec));
    }

    @Test
    void flatSpectrogramGivesNoPeaks() {
        assertTrue(finder.find(emptySpec()).isEmpty());
    }

    @Test
    void emptyInputGivesNoPeaks() {
        assertTrue(finder.find(new double[0][0]).isEmpty());
    }
}
