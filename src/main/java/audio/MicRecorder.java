package audio;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.TargetDataLine;
import java.io.ByteArrayOutputStream;
import java.util.function.DoubleConsumer;

/**
 * Records from the default microphone: 44.1 kHz, 16-bit, mono (the rate the Fingerprinter expects).
 * Blocking: call it from a background thread (a JavaFX Task), never from the UI thread.
 */
public final class MicRecorder {

    public static final int SAMPLE_RATE = 44_100;
    private static final AudioFormat FORMAT = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);

    private MicRecorder() { }

    /** True if a line with our format exists. Use it to disable the Record button. */
    public static boolean isAvailable() {
        return AudioSystem.isLineSupported(new DataLine.Info(TargetDataLine.class, FORMAT));
    }

    /**
     * Records for {@code seconds}. Stops early if the thread is interrupted (Task.cancel).
     *
     * @param levelListener called about 20 times per second with the current loudness in [0, 1]
     *                      (null if you do not need a level meter). It runs on the recording thread:
     *                      use Platform.runLater inside it to touch the UI.
     */
    public static AudioData record(double seconds, DoubleConsumer levelListener)
            throws NoMicrophoneException {
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, FORMAT);
        if (!AudioSystem.isLineSupported(info)) {
            throw new NoMicrophoneException("No microphone found (or it does not support 44.1 kHz mono).", null);
        }
        try (TargetDataLine line = (TargetDataLine) AudioSystem.getLine(info)) {
            line.open(FORMAT);
            line.start();

            int bytesWanted = (int) (seconds * SAMPLE_RATE) * 2;
            ByteArrayOutputStream out = new ByteArrayOutputStream(bytesWanted);
            byte[] chunk = new byte[SAMPLE_RATE / 20 * 2];          // about 50 ms
            while (out.size() < bytesWanted && !Thread.currentThread().isInterrupted()) {
                int n = line.read(chunk, 0, Math.min(chunk.length, bytesWanted - out.size()));
                if (n <= 0) break;
                out.write(chunk, 0, n);
                if (levelListener != null) levelListener.accept(level(chunk, n));
            }
            line.stop();
            return WavLoader.decode(out.toByteArray(), 1, SAMPLE_RATE);
        } catch (LineUnavailableException | SecurityException e) {
            throw new NoMicrophoneException(
                    "The microphone is busy or access was denied. Close other apps using it and check the OS privacy settings.", e);
        }
    }

    /** RMS loudness of 16-bit little-endian samples, scaled so normal speech/music shows around 0.3-0.8. */
    static double level(byte[] bytes, int length) {
        double sum = 0;
        int samples = length / 2;
        for (int i = 0; i < samples; i++) {
            short v = (short) ((bytes[2 * i] & 0xFF) | (bytes[2 * i + 1] << 8));
            double x = v / 32768.0;
            sum += x * x;
        }
        double rms = Math.sqrt(sum / Math.max(samples, 1));
        return Math.min(1.0, rms * 4);
    }
}
