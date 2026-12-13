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
        File fileToRead = file;
        boolean isTempFile = false;

        try {
            // 1. Si le fichier est un MP3, on le convertit d'abord en WAV temporaire
            if (file.getName().toLowerCase().endsWith(".mp3")) {
                File tempWav = File.createTempFile("converted_", ".wav");
                tempWav.deleteOnExit(); // Supprime le fichier quand la JVM s'arrête
                AudioConverter.convertMp3ToWav(file, tempWav);
                fileToRead = tempWav;
                isTempFile = true;
            }

            // 2. Lecture du fichier (qui est maintenant soit le WAV original, soit le WAV converti)
            try (AudioInputStream original = AudioSystem.getAudioInputStream(fileToRead)) {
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
            }
        } catch (UnsupportedAudioFileException | IllegalArgumentException e) {
            throw new UnsupportedAudioException(
                    "Unsupported or invalid audio file: " + file.getName(), e);
        } finally {
            // 3. Nettoyage : on supprime le fichier temporaire s'il a été créé
            if (isTempFile && fileToRead.exists()) {
                fileToRead.delete();
            }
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
