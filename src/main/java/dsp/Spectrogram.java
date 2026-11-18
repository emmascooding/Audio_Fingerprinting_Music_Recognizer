package dsp;

import audio.AudioData;

public final class Spectrogram {
    public static final int DEFAULT_FRAME_SIZE = 4096;
    public static final int DEFAULT_HOP = 2048; // 50% overlap

    private Spectrogram() {}

    /** Contract method: defaults (4096, 50% overlap). Returns [frame][bin], bins = N/2 + 1. */
    public static double[][] compute(AudioData audio) {
        return compute(audio.samples(), DEFAULT_FRAME_SIZE, DEFAULT_HOP);
    }

    public static double[][] compute(float[] samples, int frameSize, int hop) {
        if (!Fft.isPowerOfTwo(frameSize)) throw new IllegalArgumentException("frameSize must be a power of 2");
        if (hop <= 0 || hop > frameSize) throw new IllegalArgumentException("bad hop");

        int frames = samples.length < frameSize ? 0 : 1 + (samples.length - frameSize) / hop;
        int bins = frameSize / 2 + 1;
        double[][] out = new double[frames][bins];

        double[] window = Window.hann(frameSize);
        double[] re = new double[frameSize];
        double[] im = new double[frameSize];

        for (int f = 0; f < frames; f++) {
            int start = f * hop;
            for (int i = 0; i < frameSize; i++) {
                re[i] = samples[start + i] * window[i];
                im[i] = 0.0;
            }
            Fft.transformInPlace(re, im);
            double[] row = out[f];
            for (int k = 0; k < bins; k++) {
                row[k] = Math.sqrt(re[k] * re[k] + im[k] * im[k]);
            }
        }
        return out;
    }

    public static double binToHz(int bin, int frameSize, int sampleRate) {
        return (double) bin * sampleRate / frameSize;
    }
}