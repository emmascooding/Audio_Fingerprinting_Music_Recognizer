package audio;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;
import java.io.File;
import java.io.IOException;

public final class WavLoader {

    private WavLoader() {
    }

    public static AudioData loadWav(File file) throws UnsupportedAudioException, IOException {
        try (AudioInputStream original = AudioSystem.getAudioInputStream(file)) {
            AudioFormat src = original.getFormat();
            int channels = src.getChannels();

            AudioFormat target = new AudioFormat(
                    AudioFormat.Encoding.PCM_SIGNED,
                    src.getSampleRate(), 16, channels,
                    channels * 2,              // bytes per frame
                    src.getSampleRate(),
                    false);                    // false = little-endian

            try (AudioInputStream pcm = AudioSystem.getAudioInputStream(target, original)) {
                byte[] bytes = pcm.readAllBytes();
                return decode(bytes, channels, (int) src.getSampleRate());
            }
        } catch (UnsupportedAudioFileException | IllegalArgumentException e) {
            throw new UnsupportedAudioException(
                    "Unsupported or invalid WAV file: " + file.getName(), e);
        }
    }

    /**
     * Raw bytes -> mono floats in [-1, 1].
     */
    static AudioData decode(byte[] bytes, int channels, int sampleRate) {
        int frameSize = 2 * channels;               // 2 bytes per sample
        int frames = bytes.length / frameSize;      // 1 frame = 1 sample per channel
        float[] samples = new float[frames];

        for (int f = 0; f < frames; f++) {
            float sum = 0;
            for (int c = 0; c < channels; c++) {
                int i = f * frameSize + c * 2;
                // Rebuild a 16-bit number from two bytes (low byte first).
                short value = (short) ((bytes[i] & 0xFF) | (bytes[i + 1] << 8));
                sum += value / 32768f;              // 2^15, so the result is in [-1, 1)
            }
            samples[f] = sum / channels;            // average the channels = mono
        }
        return new AudioData(samples, sampleRate);
    }
}
