package dsp;

public final class Window {
    private Window() {}

    // Periodic Hann window
    public static double[] hann(int n) {
        double[] w = new double[n];
        for (int i = 0; i < n; i++) {
            w[i] = 0.5 * (1.0 - Math.cos(2.0 * Math.PI * i / n));
        }
        return w;
    }
}