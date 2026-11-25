package dsp;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import java.util.Random;

@Tag("benchmark")
class FftBenchmark {
    @Test
    void threeMinuteSong() {
        int sr = 44100, seconds = 180;
        float[] x = new float[sr * seconds];          // 7.9 M samples
        Random rnd = new Random(42);
        for (int i = 0; i < x.length; i++) x[i] = (float) (rnd.nextGaussian() * 0.1);

        for (int i = 0; i < 3; i++) Spectrogram.compute(x, 4096, 2048); // JIT warm-up

        int runs = 5;
        long best = Long.MAX_VALUE, total = 0;
        for (int i = 0; i < runs; i++) {
            long t0 = System.nanoTime();
            double[][] s = Spectrogram.compute(x, 4096, 2048);
            long dt = System.nanoTime() - t0;
            best = Math.min(best, dt);
            total += dt;
            if (s.length == 0) throw new AssertionError(); // keep JIT from discarding the result
        }
        System.out.printf("3-min song: best %.0f ms, avg %.0f ms (%d frames)%n",
                best / 1e6, total / 1e6 / runs, 1 + (x.length - 4096) / 2048);
    }
}
