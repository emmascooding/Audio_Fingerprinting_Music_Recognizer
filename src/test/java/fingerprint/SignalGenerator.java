package fingerprint;

import audio.AudioData;

import java.util.Random;

/** Test-only helper that builds synthetic signals. */
public final class SignalGenerator {

    private SignalGenerator() { }

    public static float[] sine(double freqHz, double seconds, int sampleRate) {
        int total = (int) (seconds * sampleRate);
        float[] out = new float[total];
        for (int i = 0; i < total; i++) {
            out[i] = (float) Math.sin(2 * Math.PI * freqHz * i / sampleRate);
        }
        return out;
    }

    /**
     * A fake "song": every noteSeconds a new chord of three random tones is plucked and decays.
     * The loud attack of each chord creates clear spectrogram peaks. Same seed gives the same signal.
     */
    public static float[] pluckSequence(long seed, double seconds, double noteSeconds, int sampleRate) {
        int total = (int) (seconds * sampleRate);
        int noteLength = (int) (noteSeconds * sampleRate);
        float[] out = new float[total];
        Random random = new Random(seed);
        for (int start = 0; start < total; start += noteLength) {
            double[] freqs = new double[3];
            for (int k = 0; k < freqs.length; k++) {
                freqs[k] = 200 + random.nextDouble() * 3800;   // 200 Hz .. 4 kHz
            }
            int length = Math.min(noteLength, total - start);
            for (int i = 0; i < length; i++) {
                double t = (double) i / sampleRate;
                double envelope = Math.exp(-6.0 * t);
                double sum = 0;
                for (double freq : freqs) {
                    sum += Math.sin(2 * Math.PI * freq * t);
                }
                out[start + i] = (float) (0.25 * envelope * sum);
            }
        }
        return out;
    }

    public static AudioData toAudio(float[] samples, int sampleRate) {
        // ADAPT: change the constructor call if AudioData is not (float[] samples, int sampleRate)
        return new AudioData(samples, sampleRate);
    }
}