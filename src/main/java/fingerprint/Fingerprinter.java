package fingerprint;

import audio.AudioData;
import dsp.Spectrogram;

import java.util.List;

/**
 * Orchestrates the pipeline: AudioData -> spectrogram -> peaks -> fingerprints.
 * It does no signal processing itself.
 */
public class Fingerprinter {

    /** Index and query audio must use the same rate, otherwise no hash will ever match. */
    public static final int EXPECTED_SAMPLE_RATE = 44_100;

    private final PeakFinder peakFinder;
    private final Hasher hasher;

    public Fingerprinter() {
        this(new PeakFinder(), new Hasher());
    }

    public Fingerprinter(PeakFinder peakFinder, Hasher hasher) {
        this.peakFinder = peakFinder;
        this.hasher = hasher;
    }

    /** Full pipeline, used by the library indexing service and by the Matcher. */
    public  List<Fingerprint> fingerprint(AudioData audio) {
        return hasher.hash(peaks(audio));
    }

    /** Peaks only, used by the UI to draw the constellation over the spectrogram. */
    public List<Peak> peaks(AudioData audio) {
        return peakFinder.find(spectrogram(audio));
    }

    /** Magnitude matrix {@code [timeFrame][freqBin]}, used by the UI spectrogram canvas. */
    public double[][] spectrogram(AudioData audio) {
        // ADAPT 1: change .sampleRate() if your AudioData is a class with getSampleRate()
        if (audio.sampleRate() != EXPECTED_SAMPLE_RATE) {
            throw new IllegalArgumentException(
                    "expected " + EXPECTED_SAMPLE_RATE + " Hz but got " + audio.sampleRate() + " Hz");
        }
        // ADAPT 2: change this call if compute() is an instance method of your Spectrogram
        return Spectrogram.compute(audio);
    }
}
