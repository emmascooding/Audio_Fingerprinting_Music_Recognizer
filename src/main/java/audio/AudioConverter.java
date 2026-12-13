package audio;
import javax.sound.sampled.*;
import java.io.File;
import java.io.IOException;

public class AudioConverter {

    public static File convertMp3ToWav(File mp3File, File wavFile) throws UnsupportedAudioFileException, IOException {
        // 1. Ouvrir le flux MP3
        try (AudioInputStream mp3Stream = AudioSystem.getAudioInputStream(mp3File)) {
            AudioFormat sourceFormat = mp3Stream.getFormat();

            // 2. Définir le format de sortie : PCM 16-bit, même fréquence, même canaux
            AudioFormat convertFormat = new AudioFormat(
                    AudioFormat.Encoding.PCM_SIGNED,
                    sourceFormat.getSampleRate(),
                    16,
                    sourceFormat.getChannels(),
                    sourceFormat.getChannels() * 2,
                    sourceFormat.getSampleRate(),
                    false
            );

            // 3. Convertir et écrire dans le fichier WAV
            try (AudioInputStream convertedStream = AudioSystem.getAudioInputStream(convertFormat, mp3Stream)) {
                AudioSystem.write(convertedStream, AudioFileFormat.Type.WAVE, wavFile);
            }
        }
        return wavFile;
    }
}