package audio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.sound.sampled.*;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class WavLoaderTest {

    @TempDir Path tmp;   // temporary folder, deleted after the tests

    // Helper: writes a real .wav file from 16-bit samples.
    private File writeWav(short[] samples, int channels, int rate) throws Exception {
        byte[] bytes = new byte[samples.length * 2];
        for (int i = 0; i < samples.length; i++) {
            bytes[2 * i] = (byte) samples[i];             // low byte
            bytes[2 * i + 1] = (byte) (samples[i] >> 8);  // high byte
        }
        AudioFormat fmt = new AudioFormat(rate, 16, channels, true, false);
        AudioInputStream in = new AudioInputStream(
                new ByteArrayInputStream(bytes), fmt, samples.length / channels);
        File f = tmp.resolve("test.wav").toFile();
        AudioSystem.write(in, AudioFileFormat.Type.WAVE, f);
        return f;
    }

    @Test
    void monoSamplesAreNormalised() throws Exception {
        File f = writeWav(new short[]{0, 16384, -16384, -32768}, 1, 44100);
        AudioData d = WavLoader.loadWav(f);

        assertEquals(44100, d.sampleRate());
        assertEquals(4, d.samples().length);
        assertEquals(0.5f, d.samples()[1], 1e-4);
        assertEquals(-0.5f, d.samples()[2], 1e-4);
        assertEquals(-1.0f, d.samples()[3], 1e-4);
    }

    @Test
    void stereoIsAveragedToMono() throws Exception {
        // two frames: (left, right) = (16384, -16384) then (16384, 16384)
        File f = writeWav(new short[]{16384, -16384, 16384, 16384}, 2, 22050);
        AudioData d = WavLoader.loadWav(f);

        assertEquals(2, d.samples().length);
        assertEquals(0.0f, d.samples()[0], 1e-4);   // 0.5 and -0.5 cancel out
        assertEquals(0.5f, d.samples()[1], 1e-4);
    }

    @Test
    void oneSecondOfAudioHasDurationOne() throws Exception {
        File f = writeWav(new short[8000], 1, 8000);   // 8000 samples at 8000 Hz
        assertEquals(1.0, WavLoader.loadWav(f).durationSeconds(), 1e-9);
    }

    @Test
    void textFileIsRejected() throws Exception {
        File f = tmp.resolve("fake.wav").toFile();
        Files.writeString(f.toPath(), "this is not audio");
        assertThrows(UnsupportedAudioException.class, () -> WavLoader.loadWav(f));
    }
}
