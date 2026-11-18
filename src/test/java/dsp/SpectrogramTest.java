package dsp;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpectrogramTest {
    static final int SR = 44100, N = 4096, HOP = 2048;

    private static int argMax(double[] row) {
        int best = 0;
        for (int i = 1; i < row.length; i++) if (row[i] > row[best]) best = i;
        return best;
    }

    @Test
    void hannWindowShape() {
        double[] w = Window.hann(N);
        assertEquals(0.0, w[0], 1e-12);
        assertEquals(1.0, w[N / 2], 1e-12);
        assertEquals(w[1], w[N - 1], 1e-12); // symmetric around N/2
    }

    @Test
    void frameCountMatchesFormula() {
        float[] x = new float[N + 3 * HOP];  // exactly 4 frames
        assertEquals(4, Spectrogram.compute(x, N, HOP).length);
        assertEquals(0, Spectrogram.compute(new float[N - 1], N, HOP).length);
    }

    @Test
    void twoToneSignalShowsTwoPeaksAtExpectedBins() {
        double f1 = 440, f2 = 2000;
        float[] x = new float[SR]; // 1 s
        for (int i = 0; i < x.length; i++) {
            double t = (double) i / SR;
            x[i] = (float) (0.5 * Math.sin(2 * Math.PI * f1 * t)
                    + 0.5 * Math.sin(2 * Math.PI * f2 * t));
        }
        double[][] s = Spectrogram.compute(x, N, HOP);
        double[] row = s[s.length / 2];

        int b1 = (int) Math.round(f1 * N / SR);
        int b2 = (int) Math.round(f2 * N / SR);
        assertEquals(b1, argMaxInRange(row, 0, (b1 + b2) / 2), 1);
        assertEquals(b2, argMaxInRange(row, (b1 + b2) / 2, row.length), 1);
    }

    private static int argMaxInRange(double[] r, int from, int to) {
        int best = from;
        for (int i = from; i < to; i++) if (r[i] > r[best]) best = i;
        return best;
    }

    @Test
    void chirpShowsExpectedFrequencySweep() {
        double f0 = 200, f1 = 4000, dur = 5.0;
        double k = (f1 - f0) / dur;                      // Hz per second
        float[] x = new float[(int) (SR * dur)];
        for (int i = 0; i < x.length; i++) {
            double t = (double) i / SR;
            x[i] = (float) Math.sin(2 * Math.PI * (f0 * t + 0.5 * k * t * t));
        }
        double[][] s = Spectrogram.compute(x, N, HOP);

        double prev = 0;
        for (int f = 0; f < s.length; f++) {
            double tCenter = ((double) f * HOP + N / 2.0) / SR;
            double expected = f0 + k * tCenter;
            double measured = Spectrogram.binToHz(argMax(s[f]), N, SR);
            assertEquals(expected, measured, 100.0, "frame " + f);   // ~ 1 bin + sweep inside a frame
            assertTrue(measured >= prev - 15, "sweep must rise");     // monotonic within 1-bin jitter
            prev = measured;
        }
    }
}
