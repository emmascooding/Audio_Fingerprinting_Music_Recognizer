package audio;

import javax.sound.sampled.*;
import java.io.ByteArrayOutputStream;

public class MicrophoneRecorder {

    private static final AudioFormat FORMAT = new AudioFormat(
            44100, 16, 1, true, false
    );

    private TargetDataLine line;
    private ByteArrayOutputStream out;
    private boolean isRecording = false;
    private Thread captureThread;

    public boolean isRecording() {
        return isRecording;
    }

    public void startRecording() throws LineUnavailableException {
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, FORMAT);
        if (!AudioSystem.isLineSupported(info)) {
            throw new LineUnavailableException("Microphone non supporté.");
        }

        line = (TargetDataLine) AudioSystem.getLine(info);
        line.open(FORMAT);
        line.start();
        isRecording = true;
        out = new ByteArrayOutputStream();

        // On lance un thread qui lit en continu (buffer par buffer) pendant l'enregistrement
        captureThread = new Thread(() -> {
            byte[] buffer = new byte[4096];
            while (isRecording) {
                int read = line.read(buffer, 0, buffer.length);
                if (read > 0) {
                    out.write(buffer, 0, read);
                }
            }
        });
        captureThread.start();
    }

    public AudioData stopRecording() {
        isRecording = false;
        try {
            if (captureThread != null) captureThread.join(500); // Attendre la fin de la lecture
            line.stop();
            line.close();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        byte[] audioBytes = out.toByteArray();


        return WavLoader.decode(audioBytes, 1, 44100);
    }
}