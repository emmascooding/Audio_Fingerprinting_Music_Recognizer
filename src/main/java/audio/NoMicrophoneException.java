package audio;

/** No usable microphone: none plugged in, format not supported, or another app is using it. */
public class NoMicrophoneException extends Exception {
    public NoMicrophoneException(String message, Throwable cause) {
        super(message, cause);
    }
}
