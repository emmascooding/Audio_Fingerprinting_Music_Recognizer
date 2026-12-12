package ui;

import audio.AudioData;
import audio.UnsupportedAudioException;
import db.FingerprintRepository;
import db.SongInfo;
import dsp.Spectrogram;
import fingerprint.Fingerprint;
import fingerprint.Hasher;
import fingerprint.Peak;
import fingerprint.PeakFinder;
import matching.MatchResult;
import matching.Matcher;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Glue between the UI and the signal/matching code: clip in, ranked candidates out.
 * No JavaFX in here, so it can be unit-tested.
 */
public final class RecognitionService {

    /** Below this many aligned hashes we say "no match". Tune it with Part A's accuracy numbers. */
    public static final int MIN_SCORE = 10;
    /** The winner must also beat the runner-up by this factor, otherwise the result is ambiguous. */
    public static final double MIN_MARGIN = 1.5;
    private static final int TOP_N = 5;

    /** One row of the results list. {@code relative} is score / best score, for the confidence bar. */
    public record Candidate(long songId, String title, String artist,
                            int score, double relative, double offsetSeconds) { }

    /** Everything the Recognize tab draws. */
    public record Result(List<Candidate> candidates, boolean recognized,
                         double[][] spectrogram, List<Peak> peaks) {
        public Candidate best() { return candidates.isEmpty() ? null : candidates.get(0); }
    }

    private final FingerprintRepository repository;
    private final Matcher matcher;
    private final PeakFinder peakFinder = new PeakFinder();
    private final Hasher hasher = new Hasher();

    public RecognitionService(FingerprintRepository repository, Matcher matcher) {
        this.repository = repository;
        this.matcher = matcher;
    }

    /** Full recognition, with the spectrogram and peaks so the UI can draw them. */
    public Result recognize(AudioData clip) throws UnsupportedAudioException, EmptyLibraryException, SQLException {
        requireSupported(clip);
        if (repository.countSongs() == 0) throw new EmptyLibraryException();

        double[][] spec = Spectrogram.compute(clip);
        List<Peak> peaks = peakFinder.find(spec);
        List<Fingerprint> fingerprints = hasher.hash(peaks);

        List<Candidate> candidates = rank(matcher.match(fingerprints));
        return new Result(candidates, isConfident(candidates), spec, peaks);
    }

    /** Same pipeline without the drawing data (used by the Robustness Lab, which runs it hundreds of times). */
    public List<Candidate> identify(AudioData clip) throws UnsupportedAudioException, EmptyLibraryException, SQLException {
        requireSupported(clip);
        if (repository.countSongs() == 0) throw new EmptyLibraryException();
        List<Fingerprint> fingerprints = hasher.hash(peakFinder.find(Spectrogram.compute(clip)));
        return rank(matcher.match(fingerprints));
    }

    static boolean isConfident(List<Candidate> ranked) {
        if (ranked.isEmpty()) return false;
        int best = ranked.get(0).score();
        int second = ranked.size() > 1 ? ranked.get(1).score() : 0;
        return best >= MIN_SCORE && best >= MIN_MARGIN * second;
    }

    private List<Candidate> rank(List<MatchResult> matches) throws SQLException {
        if (matches.isEmpty()) return List.of();
        Map<Long, SongInfo> songs = new HashMap<>();
        for (SongInfo s : repository.listSongs()) songs.put(s.id(), s);

        double hopSeconds = (double) Spectrogram.DEFAULT_HOP / audio_rate();
        int top = matches.get(0).score();
        List<Candidate> out = new ArrayList<>();
        for (MatchResult m : matches.subList(0, Math.min(TOP_N, matches.size()))) {
            SongInfo info = songs.get(m.songId());
            out.add(new Candidate(m.songId(),
                    info == null ? "song #" + m.songId() : info.title(),
                    info == null ? "" : info.artist(),
                    m.score(), (double) m.score() / top, m.offset() * hopSeconds));
        }
        return out;
    }

    private static double audio_rate() { return fingerprint.Fingerprinter.EXPECTED_SAMPLE_RATE; }

    /** The Fingerprinter only works at 44.1 kHz; say so clearly instead of crashing deep inside. */
    private static void requireSupported(AudioData clip) throws UnsupportedAudioException {
        if (clip.sampleRate() != fingerprint.Fingerprinter.EXPECTED_SAMPLE_RATE) {
            throw new UnsupportedAudioException(
                    "This file is " + clip.sampleRate() + " Hz. Please convert it to 44.1 kHz "
                            + "(for example: ffmpeg -i in.wav -ar 44100 out.wav).", null);
        }
        if (clip.durationSeconds() < 1.0) {
            throw new UnsupportedAudioException("The clip is too short (less than 1 second).", null);
        }
    }
}
