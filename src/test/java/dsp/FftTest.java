package dsp;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class FftTest {
    static final double EPS = 1e-9;

    static Complex[] naiveDft(double[] x) {
        int n = x.length;
        Complex[] out = new Complex[n];
        for (int k = 0; k < n; k++) {
            double re = 0, im = 0;
            for (int t = 0; t < n; t++) {
                double ang = -2 * Math.PI * k * t / n;
                re += x[t] * Math.cos(ang);
                im += x[t] * Math.sin(ang);
            }
            out[k] = new Complex(re, im);
        }
        return out;
    }

    @Test void rejectsNonPowerOfTwo() {
        assertThrows(IllegalArgumentException.class, () -> Fft.transform(new double[6]));
    }

    @Test void knownSmallExample() {
        Complex[] X = Fft.transform(new double[]{1, 2, 3, 4});
        assertEquals(10, X[0].re(), EPS);
        assertEquals(-2, X[1].re(), EPS);  assertEquals(2, X[1].im(), EPS);
        assertEquals(-2, X[2].re(), EPS);  assertEquals(0, X[2].im(), EPS);
        assertEquals(-2, X[3].re(), EPS);  assertEquals(-2, X[3].im(), EPS);
    }

    @Test void pureSineHasPeakAtCorrectBin() {
        int n = 1024, k = 50;
        double[] x = new double[n];
        for (int t = 0; t < n; t++) x[t] = Math.sin(2 * Math.PI * k * t / n);
        Complex[] X = Fft.transform(x);
        assertEquals(n / 2.0, X[k].abs(), 1e-6);
        assertEquals(n / 2.0, X[n - k].abs(), 1e-6);
        for (int i = 0; i < n; i++)
            if (i != k && i != n - k) assertEquals(0, X[i].abs(), 1e-6);
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 4, 8, 64, 1024})
    void matchesNaiveDft(int n) {
        Random r = new Random(42);
        double[] x = r.doubles(n, -1, 1).toArray();
        Complex[] fast = Fft.transform(x), slow = naiveDft(x);
        for (int i = 0; i < n; i++) {
            assertEquals(slow[i].re(), fast[i].re(), EPS);
            assertEquals(slow[i].im(), fast[i].im(), EPS);
        }
    }

    @Test void parseval() {
        double[] x = new Random(1).doubles(256, -1, 1).toArray();
        double timeE = Arrays.stream(x).map(v -> v * v).sum();
        double freqE = Arrays.stream(Fft.transform(x)).mapToDouble(c -> c.abs() * c.abs()).sum() / 256;
        assertEquals(timeE, freqE, 1e-9);
    }

    @Test void doesNotMutateInput() {
        double[] x = {1, 2, 3, 4};
        Fft.transform(x);
        assertArrayEquals(new double[]{1, 2, 3, 4}, x);
    }
}
