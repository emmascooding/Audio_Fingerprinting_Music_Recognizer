package ui;

import java.util.Random;

public class FakeSpectrogram {
    static double[][] chirp(int frames, int bins) {
        double[][] s = new double[frames][bins];
        Random rnd = new Random(42);   // fixed seed, so the picture is the same every run

        for (int f = 0; f < frames; f++) {
            // The bin where the tone sits at this moment: moves from 0 up to bins-1 over time.
            double centre = (double) f / frames * (bins - 1);

            for (int b = 0; b < bins; b++) {
                double d = b - centre;   // distance from the tone
                // Bell curve: loudest at the tone, fading quickly with distance.
                // The small random part is the background noise.
                s[f][b] = Math.exp(-d * d / (2 * 6 * 6)) + 0.001 * rnd.nextDouble();
            }
        }
        return s;
    }
}
