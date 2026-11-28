package dsp;

import audio.AudioData;

import java.util.Arrays;
import java.util.Random;

/** Ways to damage a clip, to test how well recognition survives. Every method returns a NEW AudioData. */
public final class RobustnessEngine {

    private RobustnessEngine() {}

    /**
     * Adds Gaussian noise so that (signal power / noise power) = snrDb.
     * Lower SNR = noisier: 20 dB is slightly noisy, 0 dB means noise as strong as the music.
     * Pass a seeded Random to get the same noise every time (needed for fair tests).
     */
    public static AudioData addNoise(AudioData audio, double snrDb, Random rnd) {
        float[] x = audio.samples();
        double power = 0;
        for (float v : x) power += (double) v * v;
        power /= Math.max(x.length, 1);

        // Pure silence has no signal power, so "noise at a given SNR" has no meaning: return a copy.
        if (power == 0) return new AudioData(x.clone(), audio.sampleRate());

        // SNR(dB) = 10 * log10(signalPower / noisePower), solved for the noise standard deviation.
        double sigma = Math.sqrt(power / Math.pow(10, snrDb / 10));

        float[] out = new float[x.length];
        for (int i = 0; i < x.length; i++) {
            out[i] = clamp(x[i] + rnd.nextGaussian() * sigma);
        }
        return new AudioData(out, audio.sampleRate());
    }

    /** Keeps {@code seconds} of audio starting at {@code startSeconds}. */
    public static AudioData cut(AudioData audio, double startSeconds, double seconds) {
        if (startSeconds < 0 || seconds <= 0) {
            throw new IllegalArgumentException("start must be >= 0 and length > 0");
        }
        int from = (int) Math.round(startSeconds * audio.sampleRate());
        int to = from + (int) Math.round(seconds * audio.sampleRate());
        if (to > audio.samples().length) {
            throw new IllegalArgumentException("clip goes past the end of the audio ("
                    + audio.durationSeconds() + " s long)");
        }
        return new AudioData(Arrays.copyOfRange(audio.samples(), from, to), audio.sampleRate());
    }

    /** Keeps the first {@code seconds} of audio. */
    public static AudioData cut(AudioData audio, double seconds) {
        return cut(audio, 0, seconds);
    }

    /** Multiplies every sample by factor (0.5 = half as loud, 2 = twice as loud). Clamped to [-1, 1]. */
    public static AudioData applyGain(AudioData audio, double factor) {
        if (factor < 0) throw new IllegalArgumentException("gain factor must be >= 0");
        float[] x = audio.samples();
        float[] out = new float[x.length];
        for (int i = 0; i < x.length; i++) {
            out[i] = clamp(x[i] * factor);
        }
        return new AudioData(out, audio.sampleRate());
    }

    /** Same as applyGain, but in decibels: -6 dB is about half as loud, +6 dB about twice. */
    public static AudioData applyGainDb(AudioData audio, double db) {
        return applyGain(audio, Math.pow(10, db / 20));
    }

    private static float clamp(double v) {
        return (float) Math.max(-1.0, Math.min(1.0, v));
    }
}