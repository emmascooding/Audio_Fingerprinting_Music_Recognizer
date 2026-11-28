package dsp;

import audio.AudioData;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class RobustnessEngineTest {

    private static final int RATE = 44100;

    /** One second of a 440 Hz sine at amplitude 0.3. */
    private AudioData sine() {
        float[] s = new float[RATE];
        for (int i = 0; i < s.length; i++) {
            s[i] = (float) (0.3 * Math.sin(2 * Math.PI * 440 * i / RATE));
        }
        return new AudioData(s, RATE);
    }

    private double power(float[] x) {
        double p = 0;
        for (float v : x) p += (double) v * v;
        return p / x.length;
    }

    // ---- noise ----

    @Test
    void noiseHasTheRequestedSnr() {
        AudioData clean = sine();
        for (double snr : new double[]{20, 10, 0}) {
            AudioData noisy = RobustnessEngine.addNoise(clean, snr, new Random(1));
            float[] diff = new float[clean.samples().length];
            for (int i = 0; i < diff.length; i++) diff[i] = noisy.samples()[i] - clean.samples()[i];

            double measured = 10 * Math.log10(power(clean.samples()) / power(diff));
            assertEquals(snr, measured, 0.3, "requested " + snr + " dB");
        }
    }

    @Test
    void sameSeedGivesSameNoise() {
        float[] a = RobustnessEngine.addNoise(sine(), 10, new Random(5)).samples();
        float[] b = RobustnessEngine.addNoise(sine(), 10, new Random(5)).samples();
        assertArrayEquals(a, b);
    }

    @Test
    void noiseKeepsLengthRateAndRange() {
        AudioData noisy = RobustnessEngine.addNoise(sine(), -10, new Random(2));   // very noisy
        assertEquals(RATE, noisy.samples().length);
        assertEquals(RATE, noisy.sampleRate());
        for (float v : noisy.samples()) assertTrue(v >= -1f && v <= 1f);
    }

    @Test
    void noiseOnSilenceStaysSilent() {
        AudioData silence = new AudioData(new float[1000], RATE);
        float[] out = RobustnessEngine.addNoise(silence, 10, new Random(1)).samples();
        for (float v : out) assertEquals(0f, v);
    }

    @Test
    void noiseDoesNotModifyTheOriginal() {
        AudioData clean = sine();
        float[] before = clean.samples().clone();
        RobustnessEngine.addNoise(clean, 0, new Random(1));
        assertArrayEquals(before, clean.samples());
    }

    // ---- cut ----

    @Test
    void cutReturnsTheRightSlice() {
        AudioData a = sine();
        AudioData clip = RobustnessEngine.cut(a, 0.25, 0.5);

        assertEquals(RATE / 2, clip.samples().length);
        assertEquals(0.5, clip.durationSeconds(), 1e-9);
        assertEquals(a.samples()[RATE / 4], clip.samples()[0]);   // starts at 0.25 s
    }

    @Test
    void cutFromStartKeepsTheBeginning() {
        AudioData a = sine();
        AudioData clip = RobustnessEngine.cut(a, 0.1);
        assertEquals(RATE / 10, clip.samples().length);
        assertEquals(a.samples()[0], clip.samples()[0]);
    }

    @Test
    void cutPastTheEndIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> RobustnessEngine.cut(sine(), 0.8, 0.5));
        assertThrows(IllegalArgumentException.class, () -> RobustnessEngine.cut(sine(), -1, 0.5));
        assertThrows(IllegalArgumentException.class, () -> RobustnessEngine.cut(sine(), 0));
    }

    // ---- gain ----

    @Test
    void gainScalesSamples() {
        AudioData a = sine();
        AudioData half = RobustnessEngine.applyGain(a, 0.5);
        assertEquals(a.samples()[100] * 0.5f, half.samples()[100], 1e-6);
    }

    @Test
    void gainIsClampedToTheValidRange() {
        AudioData loud = RobustnessEngine.applyGain(sine(), 100);
        for (float v : loud.samples()) assertTrue(v >= -1f && v <= 1f);
    }

    @Test
    void gainInDecibels() {
        AudioData a = sine();
        // -6.0206 dB is exactly half the amplitude
        AudioData quiet = RobustnessEngine.applyGainDb(a, -6.0206);
        assertEquals(a.samples()[100] * 0.5f, quiet.samples()[100], 1e-4);
    }

    @Test
    void negativeGainIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> RobustnessEngine.applyGain(sine(), -1));
    }
}