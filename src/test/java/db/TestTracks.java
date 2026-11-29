package db;

import audio.AudioData;
import fingerprint.SignalGenerator;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Test music: synthetic tracks generated on the fly, or real WAV files if the team provides them. */
final class TestTracks {

    static final int SAMPLE_RATE = 44_100;

    private TestTracks() { }

    /**
     * Folder with real royalty-free tracks, or null if there is none.
     * Looks at the SONGS_DIR environment variable, then at src/test/resources/songs.
     * Tracks must be 44.1 kHz WAV (ffmpeg -i in.mp3 -t 30 -ar 44100 -ac 1 out.wav).
     */
    static File realTracksFolder() {
        String env = System.getenv("SONGS_DIR");
        File[] candidates = {
                env == null || env.isBlank() ? null : new File(env),
                new File("src/test/resources/songs")
        };
        for (File dir : candidates) {
            if (dir != null && dir.isDirectory() && wavs(dir).length > 0) return dir;
        }
        return null;
    }

    static File[] wavs(File dir) {
        File[] files = dir.listFiles((d, n) -> n.toLowerCase().endsWith(".wav"));
        return files == null ? new File[0] : files;
    }

    /** Writes count deterministic fake songs (track-01.wav ...) into dir. Same seed, same audio. */
    static List<File> writeSyntheticTracks(Path dir, int count, double seconds) throws IOException {
        List<File> files = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            File f = dir.resolve(String.format("track-%02d.wav", i)).toFile();
            writeWav(f, syntheticSamples(i, seconds), SAMPLE_RATE);
            files.add(f);
        }
        return files;
    }

    /** Samples of fake song number n (1-based). Song 99999 is used as the "unknown" song. */
    static float[] syntheticSamples(int n, double seconds) {
        return SignalGenerator.pluckSequence(1000L + n, seconds, 0.5, SAMPLE_RATE);
    }

    static void writeWav(File file, float[] samples, int sampleRate) throws IOException {
        byte[] bytes = new byte[samples.length * 2];
        for (int i = 0; i < samples.length; i++) {
            short v = (short) Math.round(Math.max(-1f, Math.min(1f, samples[i])) * 32767);
            bytes[2 * i] = (byte) (v & 0xFF);
            bytes[2 * i + 1] = (byte) ((v >> 8) & 0xFF);
        }
        AudioFormat format = new AudioFormat(sampleRate, 16, 1, true, false);   // signed, little-endian
        try (AudioInputStream in = new AudioInputStream(
                new ByteArrayInputStream(bytes), format, samples.length)) {
            AudioSystem.write(in, AudioFileFormat.Type.WAVE, file);
        }
    }

    static void writeWav(File file, AudioData audio) throws IOException {
        writeWav(file, audio.samples(), audio.sampleRate());
    }
}

